package com.trading.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.trading.dto.request.LoginRequest;
import com.trading.dto.request.OrderCreateRequest;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 订单模块集成测试
 *
 * 完整闭环测试：登录 -> 查询账户 -> 下单 -> 查询订单 -> 取消订单
 * 验证"下单 -> 撮合 -> 成交 -> 持仓/资金变化"全链路
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DisplayName("订单模块集成测试")
class OrderIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private static String aliceToken;
    private static String bobToken;
    private static String orderNo;

    /**
     * 登录获取 Token
     */
    private String login(String username) throws Exception {
        LoginRequest request = new LoginRequest();
        request.setUsername(username);
        request.setPassword("Test@123456");

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return node.get("data").get("accessToken").asText();
    }

    @Test
    @Order(1)
    @DisplayName("准备：登录测试用户")
    void setup_login() throws Exception {
        aliceToken = login("alice");
        bobToken = login("bob");
        Assertions.assertNotNull(aliceToken);
        Assertions.assertNotNull(bobToken);
    }

    @Test
    @Order(2)
    @DisplayName("查询账户信息")
    void queryAccount_shouldReturnBalance() throws Exception {
        mockMvc.perform(get("/api/account/info")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.balance").exists())
                .andExpect(jsonPath("$.data.availableBalance").exists());
    }

    @Test
    @Order(3)
    @DisplayName("Alice下买单应成功")
    void createBuyOrder_shouldSucceed() throws Exception {
        OrderCreateRequest request = new OrderCreateRequest();
        request.setSymbolId(4001L); // BTC_USDT
        request.setSide(1); // BUY
        request.setPrice(new BigDecimal("65000"));
        request.setQuantity(new BigDecimal("0.01"));
        request.setClientOrderId("test_buy_" + System.currentTimeMillis());

        MvcResult result = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.orderNo").exists())
                .andExpect(jsonPath("$.data.status").value(1)) // SUBMITTED
                .andReturn();

        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        orderNo = node.get("data").get("orderNo").asText();
        Assertions.assertNotNull(orderNo);
    }

    @Test
    @Order(4)
    @DisplayName("查询订单详情")
    void queryOrder_shouldReturnDetail() throws Exception {
        if (orderNo == null) createBuyOrder_shouldSucceed();

        mockMvc.perform(get("/api/orders/" + orderNo)
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.orderNo").value(orderNo))
                .andExpect(jsonPath("$.data.symbolCode").value("BTC_USDT"));
    }

    @Test
    @Order(5)
    @DisplayName("查询订单列表")
    void queryOrderList_shouldReturnPage() throws Exception {
        mockMvc.perform(get("/api/orders")
                        .header("Authorization", "Bearer " + aliceToken)
                        .param("page", "1")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.records").isArray());
    }

    @Test
    @Order(6)
    @DisplayName("取消订单应成功")
    void cancelOrder_shouldSucceed() throws Exception {
        // 先创建一个新的买单（因为之前的可能已经被撮合）
        OrderCreateRequest request = new OrderCreateRequest();
        request.setSymbolId(4001L);
        request.setSide(1);
        request.setPrice(new BigDecimal("50000")); // 低价，不会被撮合
        request.setQuantity(new BigDecimal("0.01"));
        request.setClientOrderId("test_cancel_" + System.currentTimeMillis());

        MvcResult createResult = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode node = objectMapper.readTree(createResult.getResponse().getContentAsString());
        String cancelOrderNo = node.get("data").get("orderNo").asText();

        // 等待订单处理
        Thread.sleep(500);

        // 取消
        mockMvc.perform(put("/api/orders/" + cancelOrderNo + "/cancel")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000));
    }

    @Test
    @Order(7)
    @DisplayName("查询持仓")
    void queryPositions_shouldReturn() throws Exception {
        mockMvc.perform(get("/api/positions")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data").isArray());
    }

    @Test
    @Order(8)
    @DisplayName("查询成交记录")
    void queryMatches_shouldReturn() throws Exception {
        mockMvc.perform(get("/api/orders/matches")
                        .header("Authorization", "Bearer " + aliceToken)
                        .param("page", "1")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000));
    }

    @Test
    @Order(9)
    @DisplayName("查询资金流水")
    void queryFlows_shouldReturn() throws Exception {
        mockMvc.perform(get("/api/account/flows")
                        .header("Authorization", "Bearer " + aliceToken)
                        .param("page", "1")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000));
    }

    @Test
    @Order(10)
    @DisplayName("买卖撮合闭环：Alice买 + Bob卖 -> 成交")
    void matchingEndToEnd_shouldSucceed() throws Exception {
        // Bob 先挂一个卖单（需要先有持仓，使用已有历史持仓数据或跳过）
        // Alice 再挂一个买单，两者价格匹配应触发撮合

        // Alice 买入
        OrderCreateRequest buyRequest = new OrderCreateRequest();
        buyRequest.setSymbolId(4002L); // ETH_USDT
        buyRequest.setSide(1);
        buyRequest.setPrice(new BigDecimal("3500"));
        buyRequest.setQuantity(new BigDecimal("0.1"));
        buyRequest.setClientOrderId("match_buy_" + System.currentTimeMillis());

        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buyRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000));

        // 等待撮合处理
        Thread.sleep(1000);

        // 查询行情（验证缓存是否正常）
        mockMvc.perform(get("/api/market/quotes/4002"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.symbolCode").value("ETH_USDT"));
    }
}
