package com.leen.suite.app.persistence;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.BlockAttackInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 只扫描标记过的 Mapper，避免把 Ledger 等业务接口也注册成数据库代理。 */
@Configuration(proxyBeanMethods = false)
@MapperScan(basePackages = "com.leen.suite", annotationClass = Mapper.class)
public class PersistenceConfiguration {

    @Bean
    MetaObjectHandler auditFillHandler() {
        return new AuditFillHandler();
    }

    @Bean
    MybatisPlusInterceptor mybatisPlusInterceptor() {
        var chain = new MybatisPlusInterceptor();
        chain.addInnerInterceptor(new OptimisticLockerInnerInterceptor());
        chain.addInnerInterceptor(new BlockAttackInnerInterceptor());
        // 最后分页，由当前连接确定 H2 / PostgreSQL 方言。
        chain.addInnerInterceptor(new PaginationInnerInterceptor());
        return chain;
    }
}
