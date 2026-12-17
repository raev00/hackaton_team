package kg.tickets.exception;

/** Понятная ошибка для клиента: HTTP-код и текст. */
public class ApiException extends RuntimeException {
    private final int status;

    public ApiException(int status, String message) {
        super(message);
        this.status = status;
    }

    public int getStatus() {
        return status;
    }
}
