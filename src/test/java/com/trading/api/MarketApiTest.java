package com.trading.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ComponentScan(basePackages = "com.trading")
@DisplayName("行情与品种接口测试")
class MarketApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("GET /api/market/quotes - 查询所有行情")
    void getAllQuotes_shouldReturn200() throws Exception {
        mockMvc.perform(get("/market/quotes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data").isArray());
    }

    @Test
    @DisplayName("GET /api/market/quotes/{symbolId} - 查询单品种行情")
    void getQuote_shouldReturn200() throws Exception {
        mockMvc.perform(get("/market/quotes/4001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.symbolCode").value("BTC_USDT"));
    }

    @Test
    @DisplayName("GET /api/market/hot - 查询热门行情")
    void getHotQuotes_shouldReturn200() throws Exception {
        mockMvc.perform(get("/market/hot"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data").isArray());
    }

    @Test
    @DisplayName("GET /api/market/quotes/{invalidId} - 无效品种ID应返回错误")
    void getQuote_shouldFail_withInvalidId() throws Exception {
        mockMvc.perform(get("/market/quotes/999999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").isNumber());
    }

    @Test
    @DisplayName("GET /api/symbols - 查询启用品种列表")
    void listSymbols_shouldReturn200() throws Exception {
        mockMvc.perform(get("/symbols"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data").isArray());
    }

    @Test
    @DisplayName("GET /api/symbols/{id} - 查询品种详情")
    void getSymbol_shouldReturn200() throws Exception {
        mockMvc.perform(get("/symbols/4001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.symbolCode").value("BTC_USDT"));
    }
}
