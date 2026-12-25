package com.example.notificationstats.config

import com.example.notificationstats.common.ApiException
import com.example.notificationstats.common.ErrorCode
import com.fasterxml.jackson.databind.exc.MismatchedInputException
import org.slf4j.LoggerFactory
import org.springframework.beans.TypeMismatchException
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatusCode
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.context.request.WebRequest
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler

@RestControllerAdvice
class ErrorHandler : ResponseEntityExceptionHandler() {

    // ① 비즈니스 규칙 위반 (서비스에서 던진 것)
    @ExceptionHandler(ApiException::class)
    fun handleApi(ex: ApiException): ProblemDetail {
        log.warn("요청 거절: {}", ex.message)
        return problem(ex.errorCode, ex.message)
    }

    // ② 쿼리 파라미터 형식 오류 → 어떤 파라미터에 어떤 값이 틀렸는지
    override fun handleTypeMismatch(
        ex: TypeMismatchException, headers: HttpHeaders, status: HttpStatusCode, request: WebRequest,
    ): ResponseEntity<Any>? {
        val name = (ex as? MethodArgumentTypeMismatchException)?.name ?: ex.propertyName
        val body = problem(ErrorCode.INVALID_REQUEST, "'$name' 값 '${ex.value}'의 형식이 올바르지 않습니다.")
        return handleExceptionInternal(ex, body, headers, status, request)
    }

    // ②-1 검증 실패 (@Valid + @NotNull, @AssertTrue 등) → 필드별 메시지를 errors에 담는다
    override fun handleMethodArgumentNotValid(
        ex: MethodArgumentNotValidException, headers: HttpHeaders, status: HttpStatusCode, request: WebRequest,
    ): ResponseEntity<Any>? {
        val errors = ex.bindingResult.fieldErrors
            .groupBy { it.field }
            .mapValues { (field, fieldErrors) ->
                // 형식 변환 실패(from=abc 등)가 있으면 그 메시지를 우선한다
                if (fieldErrors.any { it.code == "typeMismatch" }) "'$field' 값의 형식이 올바르지 않습니다."
                else fieldErrors.first().defaultMessage ?: "올바르지 않은 값입니다."
            }
        val body = problem(ErrorCode.INVALID_REQUEST, "입력값을 확인해 주세요.")
            .apply { setProperty("errors", errors) }
        return handleExceptionInternal(ex, body, headers, status, request)
    }

    // ③ JSON 본문 오류 → 어떤 필드가 문제인지
    override fun handleHttpMessageNotReadable(
        ex: HttpMessageNotReadableException, headers: HttpHeaders, status: HttpStatusCode, request: WebRequest,
    ): ResponseEntity<Any>? {
        val field = (ex.cause as? MismatchedInputException)?.path
            ?.joinToString(".") { it.fieldName ?: "[${it.index}]" }
        val detail = if (field.isNullOrBlank()) "요청 본문을 읽을 수 없습니다."
        else "'$field' 값이 없거나 형식이 올바르지 않습니다."
        return handleExceptionInternal(ex, problem(ErrorCode.INVALID_REQUEST, detail), headers, status, request)
    }

    // ④ 예상 못 한 모든 예외
    @ExceptionHandler(Exception::class)
    fun handleUnexpected(ex: Exception): ProblemDetail {
        log.error("처리되지 않은 예외", ex)
        return problem(ErrorCode.INTERNAL_ERROR, null)
    }

    private fun problem(code: ErrorCode, detail: String?): ProblemDetail =
        ProblemDetail.forStatusAndDetail(code.status, detail ?: code.message)
            .apply { setProperty("code", code.name) }

    companion object {
        private val log = LoggerFactory.getLogger(ErrorHandler::class.java)
    }
}