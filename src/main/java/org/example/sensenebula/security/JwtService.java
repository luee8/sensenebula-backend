package org.example.sensenebula.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.example.sensenebula.config.AppProperties;
import org.example.sensenebula.exception.BusinessException;
import org.example.sensenebula.model.SysUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.security.SecureRandom;
import java.util.Date;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 系统用户 JWT 的签发与解析。
 *
 * <p>JWT 只用于“浏览器/前端 -> 系统后端”，与边缘节点登录返回的 sessionid 完全隔离。</p>
 */
@Service
public class JwtService {

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);
    private static final String INSECURE_DEFAULT_SECRET =
            "SensenebulaCampusFaceRecognition2026SecretKey";

    private final AppProperties properties;
    /** 已登出/已修改密码的 JWT 黑名单，key 为 jti，value 为 token 过期时间。 */
    private final Map<String, Date> revokedTokens = new ConcurrentHashMap<>();
    private Key signingKey;

    public JwtService(AppProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    public void init() {
        String secret = properties.getJwt().getSecret();
        if (secret == null || secret.trim().isEmpty() || INSECURE_DEFAULT_SECRET.equals(secret)) {
            // 不使用源码中可预测的默认密钥；未配置时生成本次进程的临时随机密钥。
            byte[] randomSecret = new byte[64];
            new SecureRandom().nextBytes(randomSecret);
            this.signingKey = Keys.hmacShaKeyFor(randomSecret);
            log.warn("未配置安全的 JWT_SECRET，已生成临时随机密钥；重启后现有 JWT 将失效，生产环境请配置固定 JWT_SECRET");
            return;
        }
        if (secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("app.jwt.secret 至少需要 32 字节，请通过 JWT_SECRET 配置安全密钥");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    /** 登录成功后签发 token。 */
    public String createToken(SysUser user) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + properties.getJwt().getExpireMinutes() * 60_000L);
        String role = user.getRole() == null ? "" : user.getRole().getRoleCode();
        purgeExpiredRevocations();
        return Jwts.builder()
                .setSubject(String.valueOf(user.getUserId()))
                .setId(UUID.randomUUID().toString())
                .claim("username", user.getUsername())
                .claim("realName", user.getRealName())
                .claim("role", role)
                .setIssuer(properties.getJwt().getIssuer())
                .setIssuedAt(now)
                .setExpiration(expiry)
                .signWith(signingKey, SignatureAlgorithm.HS256)
                .compact();
    }

    /** 解析并校验收到的 token。 */
    public Claims parseToken(String token) {
        try {
            Claims claims = Jwts.parserBuilder()
                    .setSigningKey(signingKey)
                    .requireIssuer(properties.getJwt().getIssuer())
                    .build()
                    .parseClaimsJws(token)
                    .getBody();
            // 旧版本签发的 token 没有 jti，无法被登出黑名单撤销，强制重新登录。
            if (claims.getId() == null || claims.getId().isEmpty()) {
                throw new BusinessException(401, "登录令牌格式已更新，请重新登录");
            }
            if (isRevoked(claims)) {
                throw new BusinessException(401, "登录令牌已失效，请重新登录");
            }
            return claims;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(401, "登录令牌无效或已过期，请重新登录");
        }
    }

    /** 登出或修改密码时撤销当前 token；服务重启后黑名单清空，生产环境可替换为持久化存储。 */
    public void revokeToken(String token) {
        if (token == null || token.trim().isEmpty()) {
            return;
        }
        try {
            Claims claims = parseToken(token);
            String jti = claims.getId();
            Date expiry = claims.getExpiration();
            if (jti != null && expiry != null && expiry.after(new Date())) {
                revokedTokens.put(jti, expiry);
            }
            purgeExpiredRevocations();
        } catch (Exception ignored) {
            // 无效/已撤销的 token 无需再次撤销。
        }
    }

    private boolean isRevoked(Claims claims) {
        String jti = claims.getId();
        if (jti == null || jti.isEmpty()) {
            return false;
        }
        Date expiry = revokedTokens.get(jti);
        if (expiry == null) {
            return false;
        }
        if (!expiry.after(new Date())) {
            revokedTokens.remove(jti);
            return false;
        }
        return true;
    }

    private void purgeExpiredRevocations() {
        Date now = new Date();
        revokedTokens.entrySet().removeIf(entry -> !entry.getValue().after(now));
    }

    public Long getUserId(String token) {
        return Long.valueOf(parseToken(token).getSubject());
    }

    public long getExpireSeconds() {
        return properties.getJwt().getExpireMinutes() * 60L;
    }
}
