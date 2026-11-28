package mx.equifarma;

import java.util.List;

public class BusinessValidationException extends RuntimeException {
    private final List<String> errors;

    public BusinessValidationException(List<String> errors) {
        super("El pedido tiene campos pendientes.");
        this.errors = List.copyOf(errors);
    }

    public List<String> errors() {
        return errors;
    }
}
