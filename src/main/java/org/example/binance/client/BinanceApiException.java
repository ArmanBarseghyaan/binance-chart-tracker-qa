package org.example.binance.client;

/**
 * Typed exception representing Binance REST/WebSocket communication, rate-limit, or parsing failures.
 */
public class BinanceApiException extends RuntimeException {

    public enum ErrorType {
        INVALID_SYMBOL,
        INVALID_INTERVAL,
        RATE_LIMIT,
        TIMEOUT,
        NETWORK_ERROR,
        HTTP_ERROR,
        PARSE_ERROR
    }

    private final ErrorType errorType;
    private final int httpStatus;
    private final int binanceCode;

    public BinanceApiException(ErrorType errorType, String message) {
        this(errorType, -1, 0, message, null);
    }

    public BinanceApiException(ErrorType errorType, String message, Throwable cause) {
        this(errorType, -1, 0, message, cause);
    }

    public BinanceApiException(ErrorType errorType, int httpStatus, int binanceCode, String message) {
        this(errorType, httpStatus, binanceCode, message, null);
    }

    public BinanceApiException(ErrorType errorType, int httpStatus, int binanceCode, String message, Throwable cause) {
        super(message, cause);
        this.errorType = errorType;
        this.httpStatus = httpStatus;
        this.binanceCode = binanceCode;
    }

    public ErrorType getErrorType() {
        return errorType;
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    public int getBinanceCode() {
        return binanceCode;
    }
}
