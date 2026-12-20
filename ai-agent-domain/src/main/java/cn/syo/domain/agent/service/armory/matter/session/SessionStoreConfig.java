package cn.syo.domain.agent.service.armory.matter.session;

import com.google.adk.sessions.BaseSessionService;
import com.google.adk.sessions.InMemorySessionService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class  SessionStoreConfig {
    @Bean
    BaseSessionService agentSessionService() {
        return new InMemorySessionService();
    }
}