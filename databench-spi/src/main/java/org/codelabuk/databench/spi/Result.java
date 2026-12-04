package org.codelabuk.databench.spi;

/**
 * The outcome of one operation, with the data units it moved. Units an adapter does not use stay 0; the engine sums
 * them per interval (rows/s, bytes/s, messages/s, tokens/s).
 *
 * @param ok       whether the operation succeeded
 * @param error    short reason when it failed (grouped in the results, so keep it free of ids and timestamps)
 * @param rows     rows read or written
 * @param bytes    payload bytes read or written
 * @param messages messages produced or consumed
 * @param tokens   tokens generated or processed (AI adapters)
 */
public record Result(boolean ok, String error, long rows, long bytes, long messages, long tokens) {

    private static final Result OK = new Result(true, null, 0, 0, 0, 0);

    public Result {
        if (rows < 0 || bytes < 0 || messages < 0 || tokens < 0)
            throw new IllegalArgumentException("units cannot be negative");
        if (!ok && (error == null || error.isBlank()))
            error = "failed";
    }

    public static Result success() {
        return OK;
    }

    public static Result failed(String error) {
        return new Result(false, error, 0, 0, 0, 0);
    }

    public Result withRows(long n) {
        return new Result(ok, error, n, bytes, messages, tokens);
    }

    public Result withBytes(long n) {
        return new Result(ok, error, rows, n, messages, tokens);
    }

    public Result withMessages(long n) {
        return new Result(ok, error, rows, bytes, n, tokens);
    }

    public Result withTokens(long n) {
        return new Result(ok, error, rows, bytes, messages, n);
    }
}
