package com.trading.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.trading.entity.MarketQuote;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface MarketQuoteMapper extends BaseMapper<MarketQuote> {
}
