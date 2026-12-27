package cn.syo.domain.agent.service.armory.matter.session;

import cn.syo.domain.agent.repository.SessionSnapshotStore;
import cn.syo.domain.agent.service.chat.SnapshotSessionService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SessionStoreConfig {
    @Bean
    SnapshotSessionService agentSessionService(SessionSnapshotStore store) {
        return new SnapshotSessionService(store);
    }
}
