package org.example.sensenebula.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.example.sensenebula.config.AppProperties;
import org.example.sensenebula.exception.BusinessException;
import org.example.sensenebula.model.SysUser;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Date;

/**
 * 系统用户 JWT 的签发与解析。
 *
 * <p>JWT 只用于“浏览器/前端 -> 系统后端”，与边缘节点登录返回的 sessionid 完全隔离。</p>
 */
@Service
public class JwtService {

    private final AppProperties properties;
    private Key signingKey;

    public JwtService(AppProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    public void init() {
        String secret = properties.getJwt().getSecret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("app.jwt.secret 至少需要 32 字节，请通过 JWT_SECRET 配置安全密钥");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    /** 登录成功后签发 token。 */
    public String createToken(SysUser user) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + properties.getJwt().getExpireMinutes() * 60_000L);
        String role = user.getRole() == null ? "" : user.getRole().getRoleCode();
        return Jwts.builder()
                .setSubject(String.valueOf(user.getUserId()))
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
            return Jwts.parserBuilder()
                    .setSigningKey(signingKey)
                    .requireIssuer(properties.getJwt().getIssuer())
                    .build()
                    .parseClaimsJws(token)
                    .getBody();
        } catch (Exception e) {
            throw new BusinessException(401, "登录令牌无效或已过期，请重新登录");
        }
    }

    public Long getUserId(String token) {
        return Long.valueOf(parseToken(token).getSubject());
    }

    public long getExpireSeconds() {
        return properties.getJwt().getExpireMinutes() * 60L;
    }
}
