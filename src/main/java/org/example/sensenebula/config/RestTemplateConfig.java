package org.example.sensenebula.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

/**
 * 调用边缘节点用的 RestTemplate。
 * 单次请求设置连接超时和读取超时，避免设备离线时把线程长时间挂住。
 */
@Configuration
public class RestTemplateConfig {

    @Bean
    public RestTemplate edgeRestTemplate(AppProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.getEdge().getConnectTimeoutMs());
        factory.setReadTimeout(properties.getEdge().getReadTimeoutMs());
        return new RestTemplate(factory);
    }
}
