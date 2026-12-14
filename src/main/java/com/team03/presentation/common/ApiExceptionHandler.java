package com.team03.presentation.common;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidation(
            MethodArgumentNotValidException exception, HttpServletRequest request) {
        Map<String, String> violations = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors().forEach(error ->
                violations.putIfAbsent(error.getField(), error.getDefaultMessage()));
        return response(HttpStatus.BAD_REQUEST, "요청값을 확인해 주세요", request, violations);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleConstraintViolation(
            ConstraintViolationException exception, HttpServletRequest request) {
        Map<String, String> violations = new LinkedHashMap<>();
        exception.getConstraintViolations().forEach(violation ->
                violations.putIfAbsent(
                        violation.getPropertyPath().toString(), violation.getMessage()));
        return response(HttpStatus.BAD_REQUEST, "요청값을 확인해 주세요", request, violations);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleUnreadable(
            HttpMessageNotReadableException exception, HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, "JSON 요청 형식이 올바르지 않습니다", request, Map.of());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiErrorResponse> handleBadRequest(
            IllegalArgumentException exception, HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, userMessage(exception), request, Map.of());
    }

    @ExceptionHandler(SecurityException.class)
    public ResponseEntity<ApiErrorResponse> handleForbidden(
            SecurityException exception, HttpServletRequest request) {
        return response(HttpStatus.FORBIDDEN, userMessage(exception), request, Map.of());
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ApiErrorResponse> handleConflict(
            IllegalStateException exception, HttpServletRequest request) {
        return response(HttpStatus.CONFLICT, userMessage(exception), request, Map.of());
    }

    private ResponseEntity<ApiErrorResponse> response(
            HttpStatus status, String message, HttpServletRequest request,
            Map<String, String> violations) {
        ApiErrorResponse body = new ApiErrorResponse(
                Instant.now(), status.value(), status.getReasonPhrase(), message,
                request.getRequestURI(), violations);
        return ResponseEntity.status(status).body(body);
    }

    /** 도메인의 내부 식별자와 영문 예외 문구를 사용자 화면에 그대로 노출하지 않는다. */
    private String userMessage(RuntimeException exception) {
        String technicalMessage = exception.getMessage() == null ? "" : exception.getMessage();

        if (technicalMessage.startsWith("Unknown facility:")) {
            return "선택한 시설을 찾을 수 없습니다. 시설 목록을 새로고침해 주세요.";
        }
        if (technicalMessage.startsWith("Unknown department:")) {
            return "선택한 담당 부서를 찾을 수 없습니다. 부서 목록을 새로고침해 주세요.";
        }
        if (startsWithAny(technicalMessage,
                "Unknown task:", "Unknown item ", "Malformed work item id:")) {
            return "선택한 작업을 찾을 수 없습니다. 작업 목록을 새로고침해 주세요.";
        }
        if (startsWithAny(technicalMessage,
                "Unknown assignment:", "Unknown active assignment:")) {
            return "현재 처리할 수 있는 배정 정보를 찾지 못했습니다. 작업 목록을 새로고침해 주세요.";
        }
        if (technicalMessage.startsWith("Department is already set for")) {
            return "개인 일정으로 반려된 작업은 기존 담당 부서에서 다시 배정해 주세요.";
        }
        if (technicalMessage.startsWith("Choose a department before assigning")) {
            return "담당 부서를 먼저 선택한 뒤 후보를 조회해 주세요.";
        }
        if (technicalMessage.startsWith("Worker ")
                && technicalMessage.contains(" is not in department ")) {
            return "선택한 담당자가 해당 부서의 후보가 아닙니다. 후보를 다시 조회해 주세요.";
        }
        if (technicalMessage.startsWith("Item is not waiting for assignment:")) {
            return "이미 배정되었거나 처리 중인 작업입니다. 배정 대기 목록을 새로고침해 주세요.";
        }
        if (technicalMessage.equals("The assignment has already been accepted")) {
            return "이미 수락한 배정입니다. 작업 목록을 새로고침해 주세요.";
        }
        if (startsWithAny(technicalMessage,
                "A rejected assignment cannot be accepted",
                "Only an active assignment can be rejected")) {
            return "이미 처리되었거나 반려된 배정입니다. 작업 목록을 새로고침해 주세요.";
        }
        if (technicalMessage.equals("Accept the assignment before starting work")) {
            return "배정을 먼저 수락한 뒤 작업을 시작해 주세요.";
        }
        if (technicalMessage.startsWith("Start work before submitting a report")) {
            return "작업을 시작한 뒤 처리 내용을 보고해 주세요.";
        }
        if (technicalMessage.startsWith("The work report has already been completed")) {
            return "이미 완료 보고된 작업입니다. 작업 목록을 새로고침해 주세요.";
        }
        if (startsWithAny(technicalMessage,
                "Cannot accept an assignment while ",
                "Cannot start work while ",
                "Cannot submit a work report while ",
                "Cannot reject an assignment while ")) {
            return "현재 작업 상태에서는 요청한 처리를 할 수 없습니다. 작업 목록을 새로고침해 주세요.";
        }
        if (startsWithAny(technicalMessage,
                "Only the assigned worker may process ",
                "Only the original inspector may review this task",
                "The reviewer must be the original inspector")) {
            return "이 작업을 처리할 권한이 없습니다.";
        }
        if (startsWithAny(technicalMessage,
                "Task must be pending review:",
                "Every item must have a final completion report",
                "Every item must be pending review:")) {
            return "아직 검토할 수 없는 작업입니다. 모든 세부 작업의 완료 보고를 확인해 주세요.";
        }
        if (technicalMessage.equals("The task was confirmed with different judgments")
                || technicalMessage.equals("The task already has a different confirmed review")) {
            return "이미 다른 내용으로 검토가 완료된 작업입니다.";
        }
        if (startsWithAny(technicalMessage,
                "Provide exactly one judgment for each item",
                "Missing judgment for item ",
                "Duplicate item number: ",
                "Duplicate or unrelated item in review",
                "A review must include every item")) {
            return "모든 세부 작업의 검토 결과를 한 번씩 입력해 주세요.";
        }
        if (technicalMessage.equals("A Non-Pass judgment needs new repair details")) {
            return "Non-Pass 항목의 재작업 내용을 입력해 주세요.";
        }
        if (technicalMessage.equals("A Pass judgment cannot request further repair")) {
            return "PASS 항목에는 재작업 내용을 입력할 수 없습니다.";
        }
        if (technicalMessage.equals("Result ID already used for a different submission")) {
            return "이미 등록된 점검 결과입니다. 점검 내역을 새로고침해 주세요.";
        }

        if (exception instanceof SecurityException) {
            return "이 작업을 처리할 권한이 없습니다.";
        }
        if (exception instanceof IllegalStateException) {
            return "현재 상태에서는 요청한 작업을 처리할 수 없습니다. 화면을 새로고침해 주세요.";
        }
        return "입력한 정보를 확인한 뒤 다시 시도해 주세요.";
    }

    private boolean startsWithAny(String value, String... prefixes) {
        for (String prefix : prefixes) {
            if (value.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }
}
