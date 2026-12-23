package ao.agt.emulator;

final class CallError extends RuntimeException {
    final int status;
    final String code;
    final boolean listShape;

    CallError(int status, String code, String description, boolean listShape) {
        super(description);
        this.status = status;
        this.code = code;
        this.listShape = listShape;
    }
}
