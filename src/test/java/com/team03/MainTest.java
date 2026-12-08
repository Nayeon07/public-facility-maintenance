package com.team03;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MainTest {

    @Test
    void runsEndToEndScenario() {
        PrintStream original = System.out;
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(output, true, StandardCharsets.UTF_8));
            Main.main(new String[0]);
        } finally {
            System.setOut(original);
        }

        String result = output.toString(StandardCharsets.UTF_8);
        assertAll(
                () -> assertTrue(result.contains("[신고]")),
                () -> assertTrue(result.contains("[완료 보고] 작업 상태 PENDING_REVIEW")),
                () -> assertTrue(result.contains("[결과 검토] PASS / 최종 상태 COMPLETED"))
        );
    }
}
