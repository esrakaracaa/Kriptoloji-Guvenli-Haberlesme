public class KeyExchange {

    public enum Method {
        NONE,
        RSA_2048,
        DH_2048,
        ECC_ECDH,
        KYBER_ML_KEM_768
    }

    private final Method method;

    public KeyExchange(Method method) {
        this.method = (method == null) ? Method.NONE : method;
    }

    public Method getMethod() {
        return method;
    }

    public byte[] generateSessionKey() {
        switch (method) {
            case NONE:
                return null;
            case RSA_2048:
                return new byte[16];
            case DH_2048:
                return new byte[16];
            case ECC_ECDH:
                return new byte[16];
            case KYBER_ML_KEM_768:
                return new byte[16];
            default:
                return null;
        }
    }
}