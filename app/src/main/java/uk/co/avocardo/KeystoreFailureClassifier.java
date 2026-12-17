package uk.co.avocardo;

import android.os.Build;
import android.annotation.TargetApi;
import android.security.keystore.KeyPermanentlyInvalidatedException;
import android.security.keystore.UserNotAuthenticatedException;
import javax.crypto.BadPaddingException;

/** Retry only explicitly supported platform backoff failures. Unknown causes,
 * broken/missing keys, bad authentication tags and non-time-based platform
 * recovery policies remain fail-closed. No messages or secret values logged. */
final class KeystoreFailureClassifier {
    private KeystoreFailureClassifier(){}
    static long retryHint(Throwable failure){
        try{return retryHint(failure,Build.VERSION.SDK_INT);}
        catch(RuntimeException|LinkageError unavailable){return KeystoreRetryState.NO_RETRY;}
    }
    static long retryHint(Throwable failure,int api){
        long hint=KeystoreRetryState.NO_RETRY;
        Throwable cause=failure;
        for(int depth=0;cause!=null&&depth<12;depth++){
            if(cause instanceof BadPaddingException||cause instanceof KeyPermanentlyInvalidatedException
                ||cause instanceof UserNotAuthenticatedException||cause instanceof SecureSettings.Unavailable
                ||cause instanceof IllegalArgumentException)return KeystoreRetryState.NO_RETRY;
            if(api>=31&&Api31.busy(cause))hint=Math.max(hint,Api31.hint(cause));
            if(api>=33&&Api33.keystore(cause)){
                long platform=Api33.hint(cause);
                if(platform<0)return KeystoreRetryState.NO_RETRY;
                hint=Math.max(hint,platform);
            }
            Throwable next=cause.getCause();
            if(next==cause)return KeystoreRetryState.NO_RETRY;
            cause=next;
        }
        return cause==null?hint:KeystoreRetryState.NO_RETRY;
    }
    @TargetApi(31)
    private static final class Api31 {
        static boolean busy(Throwable cause){return cause instanceof android.security.keystore.BackendBusyException;}
        static long hint(Throwable cause){return ((android.security.keystore.BackendBusyException)cause).getBackOffHintMillis();}
    }
    @TargetApi(33)
    private static final class Api33 {
        static boolean keystore(Throwable cause){return cause instanceof android.security.KeyStoreException;}
        static long hint(Throwable cause){
            android.security.KeyStoreException error=(android.security.KeyStoreException)cause;
            int code=error.getNumericErrorCode();
            if(code==android.security.KeyStoreException.ERROR_KEY_DOES_NOT_EXIST
                ||code==android.security.KeyStoreException.ERROR_KEY_CORRUPTED
                ||code==android.security.KeyStoreException.ERROR_PERMISSION_DENIED
                ||code==android.security.KeyStoreException.ERROR_INCORRECT_USAGE)
                return KeystoreRetryState.NO_RETRY;
            if(!error.isTransientFailure()||error.requiresUserAuthentication()
                ||error.getRetryPolicy()!=android.security.KeyStoreException.RETRY_WITH_EXPONENTIAL_BACKOFF)
                return KeystoreRetryState.NO_RETRY;
            return 0L;
        }
    }
}
