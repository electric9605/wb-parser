package com.example.parser;

import com.example.parser.dto.WildberriesFeedback;
import com.example.parser.parser.WildberriesReviewMapper;
import org.openjdk.jmh.annotations.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Fork(2)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
public class MappingBenchmark {
    @Param({"100", "1000"}) public int size;
    private List<WildberriesFeedback> rows;
    private final WildberriesReviewMapper mapper = new WildberriesReviewMapper();

    @Setup
    public void setup() {
        rows = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            var f = new WildberriesFeedback();
            f.setNmId(i % 5 == 0 ? 2L : 1L);
            f.setId("id-" + i);
            f.setCreatedDate("2026-01-03T10:15:30Z");
            f.setProductValuation(i % 5 + 1);
            rows.add(f);
        }
        if (loop() != stream() || stream() != parallelStream()) throw new AssertionError();
    }

    private int score(WildberriesFeedback f) {
        var row = mapper.toReview(f);
        return row.getRating() + row.getReviewDate().getDayOfYear() + row.getProductUrl().length();
    }

    @Benchmark public int loop() {
        int total = 0;
        for (var f : rows) if (f.getNmId() == 1L) total += score(f);
        return total;
    }
    @Benchmark public int stream() {
        return rows.stream().filter(f -> f.getNmId() == 1L).mapToInt(this::score).sum();
    }
    @Benchmark public int parallelStream() {
        return rows.parallelStream().filter(f -> f.getNmId() == 1L).mapToInt(this::score).sum();
    }
}
