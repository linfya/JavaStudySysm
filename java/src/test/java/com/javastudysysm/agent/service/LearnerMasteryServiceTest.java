package com.javastudysysm.agent.service;

import com.javastudysysm.agent.entity.KnowledgePointEntity;
import com.javastudysysm.agent.entity.LearnerMasteryEntity;
import com.javastudysysm.agent.mapper.KnowledgePointMapper;
import com.javastudysysm.agent.mapper.LearnerMasteryMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LearnerMasteryServiceTest {

    @Test
    void shouldClampMasteryAndScheduleSpacedRepetition() {
        KnowledgePointMapper pointMapper = Mockito.mock(KnowledgePointMapper.class);
        LearnerMasteryMapper masteryMapper = Mockito.mock(LearnerMasteryMapper.class);

        KnowledgePointEntity point = new KnowledgePointEntity();
        point.setId(7L);
        point.setCode("concurrency");
        point.setName("多线程与并发");
        when(pointMapper.selectByCode("concurrency")).thenReturn(point);
        when(masteryMapper.selectByUserAndPoint(1L, 7L)).thenReturn(null);

        LearnerMasteryService service = new LearnerMasteryService(pointMapper, masteryMapper);
        service.applyObservation(1L, "concurrency", 0.12, true, "掌握线程池核心参数");

        ArgumentCaptor<LearnerMasteryEntity> captor = ArgumentCaptor.forClass(LearnerMasteryEntity.class);
        verify(masteryMapper).insert(captor.capture());

        LearnerMasteryEntity saved = captor.getValue();
        assertThat(saved.getMastery()).isEqualByComparingTo(new BigDecimal("0.420"));
        assertThat(saved.getCorrectCount()).isEqualTo(1);
        assertThat(saved.getWrongCount()).isEqualTo(0);
        assertThat(saved.getNextReviewAt()).isAfter(LocalDateTime.now().plusDays(2));
    }

    @Test
    void shouldScheduleNextDayReviewOnWeakObservation() {
        LearnerMasteryService service = new LearnerMasteryService(
                Mockito.mock(KnowledgePointMapper.class),
                Mockito.mock(LearnerMasteryMapper.class)
        );
        LocalDateTime now = LocalDateTime.of(2026, 12, 12, 18, 0);
        assertThat(service.computeNextReviewAt(now, 0.72, false)).isEqualTo(now.plusDays(1));
        assertThat(service.computeNextReviewAt(now, 0.72, true)).isEqualTo(now.plusDays(7));
        assertThat(service.computeNextReviewAt(now, 0.90, true)).isEqualTo(now.plusDays(14));
    }
}
