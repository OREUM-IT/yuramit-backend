package com.oreumit.yuramit.global.config;

import com.oreumit.yuramit.global.client.DataServerProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

// 외부 서버 호출 설정. 오름잇 Supabase 설정(SupabaseProperties)은 SecurityConfig가 등록한다.
@Configuration
@EnableConfigurationProperties(DataServerProperties.class)
public class ClientConfig {}
