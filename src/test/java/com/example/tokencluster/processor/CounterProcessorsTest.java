package com.example.tokencluster.processor;

import org.junit.jupiter.api.Test;

import java.util.AbstractMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class CounterProcessorsTest {

    @Test
    void nextNumberStartsAtOneAndCountsUp() {
        Map.Entry<String, Long> counter = new AbstractMap.SimpleEntry<>("20261223", null);
        NextNumberProcessor next = new NextNumberProcessor();

        assertThat(next.process(counter)).isEqualTo(1L);
        assertThat(next.process(counter)).isEqualTo(2L);
        assertThat(counter.getValue()).isEqualTo(2L);
    }

    @Test
    void setIfHigherRaisesTheCounter() {
        Map.Entry<String, Long> counter = new AbstractMap.SimpleEntry<>("20261223", 3L);

        assertThat(new SetIfHigherProcessor(7).process(counter)).isEqualTo(7L);
        assertThat(counter.getValue()).isEqualTo(7L);
    }

    @Test
    void setIfHigherNeverLowersTheCounter() {
        Map.Entry<String, Long> counter = new AbstractMap.SimpleEntry<>("20261223", 9L);

        assertThat(new SetIfHigherProcessor(4).process(counter)).isEqualTo(9L);
        assertThat(counter.getValue()).isEqualTo(9L);
    }

    @Test
    void setIfHigherOnMissingCounter() {
        Map.Entry<String, Long> counter = new AbstractMap.SimpleEntry<>("20261223", null);

        assertThat(new SetIfHigherProcessor(5).process(counter)).isEqualTo(5L);
        assertThat(new SetIfHigherProcessor(5).process(counter)).isEqualTo(5L); // idempotent
    }
}
