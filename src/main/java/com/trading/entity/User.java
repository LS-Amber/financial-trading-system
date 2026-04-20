package com.trading.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 用户实体
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_user")
public class User extends BaseEntity {

    /** 用户名（唯一） */
    private String username;

    /** 密码哈希（BCrypt） */
    private String password;

    /** 昵称 */
    private String nickname;

    /** 邮箱 */
    private String email;

    /** 手机号 */
    private String phone;

    /** 角色: 0=普通用户, 1=管理员 */
    private Integer role;

    /** 状态: 1=正常, 0=禁用 */
    private Integer status;
}
