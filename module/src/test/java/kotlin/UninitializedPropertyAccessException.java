package kotlin;

/** Test-only stand-in for Kotlin's exception (module has no Kotlin runtime). */
public class UninitializedPropertyAccessException extends RuntimeException {
    public UninitializedPropertyAccessException(String message) { super(message); }
}
