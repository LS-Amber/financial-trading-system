package com.trading.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.trading.common.result.Result;
import com.trading.dto.request.LoginRequest;
import com.trading.dto.request.RegisterRequest;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 认证模块集成测试
 *
 * 使用 SpringBootTest 启动完整 Spring 上下文
 * 验证注册->登录->获取用户信息的完整链路
 *
 * 注意：需要数据库和 Redis 可用
 * 推荐使用 docker-compose 启动后运行
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DisplayName("认证模块集成测试")
class AuthIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private static String accessToken;

    @Test
    @Order(1)
    @DisplayName("注册新用户应成功")
    void register_shouldSucceed() throws Exception {
        RegisterRequest request = new RegisterRequest();
        request.setUsername("testuser_" + System.currentTimeMillis());
        request.setPassword("Test@123456");
        request.setNickname("测试用户");
        request.setEmail("test@example.com");

        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000));
    }

    @Test
    @Order(2)
    @DisplayName("重复注册相同用户名应失败")
    void register_shouldFail_whenDuplicate() throws Exception {
        String uniqueName = "dupuser_" + System.currentTimeMillis();
        RegisterRequest request = new RegisterRequest();
        request.setUsername(uniqueName);
        request.setPassword("Test@123456");

        // 第一次注册
        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        // 第二次注册同一用户名
        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(2002)); // USER_ALREADY_EXISTS
    }

    @Test
    @Order(3)
    @DisplayName("使用测试数据用户登录应成功")
    void login_shouldSucceed_withTestUser() throws Exception {
        LoginRequest request = new LoginRequest();
        request.setUsername("alice");
        request.setPassword("Test@123456");

        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.accessToken").exists())
                .andExpect(jsonPath("$.data.userId").exists())
                .andReturn();

        // 保存 token 供后续测试使用
        String json = result.getResponse().getContentAsString();
        var node = objectMapper.readTree(json);
        accessToken = node.get("data").get("accessToken").asText();
        Assertions.assertNotNull(accessToken);
    }

    @Test
    @Order(4)
    @DisplayName("错误密码登录应失败")
    void login_shouldFail_withWrongPassword() throws Exception {
        LoginRequest request = new LoginRequest();
        request.setUsername("alice");
        request.setPassword("WrongPassword");

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(2003)); // USER_PASSWORD_ERROR
    }

    @Test
    @Order(5)
    @DisplayName("携带Token获取用户信息应成功")
    void getCurrentUser_shouldSucceed_withToken() throws Exception {
        if (accessToken == null) {
            // 先登录获取 token
            login_shouldSucceed_withTestUser();
        }

        mockMvc.perform(get("/auth/me")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.username").value("alice"));
    }

    @Test
    @Order(6)
    @DisplayName("无Token访问受保护接口应返回401")
    void shouldReturn401_withoutToken() throws Exception {
        mockMvc.perform(get("/auth/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1003)); // UNAUTHORIZED
    }

    @Test
    @Order(7)
    @DisplayName("参数校验：用户名为空应失败")
    void register_shouldFail_withBlankUsername() throws Exception {
        RegisterRequest request = new RegisterRequest();
        request.setUsername("");
        request.setPassword("Test@123456");

        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1002)); // PARAM_ERROR
    }
}
