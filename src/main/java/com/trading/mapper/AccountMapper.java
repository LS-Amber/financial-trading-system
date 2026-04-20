package com.trading.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.trading.entity.Account;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface AccountMapper extends BaseMapper<Account> {
}
