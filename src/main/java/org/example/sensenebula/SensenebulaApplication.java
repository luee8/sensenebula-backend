package org.example.sensenebula;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

import org.example.sensenebula.config.AppProperties;

/**
 * 智慧校园人脸识别管理系统后端启动类。
 *
 * <p>后端承担四类职责：
 * 1. 通过 HTTP/JSON 调用 SenseNebula-AIE 边缘节点，维护 edge sessionid；
 * 2. 将抓拍、告警、人像库和人员等边缘数据清洗后写入 MySQL；
 * 3. 提供 JWT 鉴权的 REST 接口供前端调用；
 * 4. 定时同步边缘数据，并支持手动触发和推送接收。</p>
 */
@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(AppProperties.class)
public class SensenebulaApplication {

    public static void main(String[] args) {
        SpringApplication.run(SensenebulaApplication.class, args);
    }
}
