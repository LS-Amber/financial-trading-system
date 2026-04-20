package com.trading;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 金融撮合交易系统启动类
 */
@EnableAsync
@EnableScheduling
@SpringBootApplication(scanBasePackages = "com.trading")
@MapperScan("com.trading.mapper")
public class TradingApplication {

    public static void main(String[] args) {
        SpringApplication.run(TradingApplication.class, args);
    }
}
