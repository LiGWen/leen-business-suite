package com.leen.suite.app.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;

/** 只扫描标记过的 Mapper，避免把 Ledger 等业务接口也注册成数据库代理。 */
@Configuration(proxyBeanMethods = false)
@MapperScan(basePackages = "com.leen.suite", annotationClass = Mapper.class)
public class PersistenceConfiguration {}
