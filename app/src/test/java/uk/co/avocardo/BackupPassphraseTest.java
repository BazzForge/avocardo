package uk.co.avocardo;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public class BackupPassphraseTest {
    @Test public void validationPreservesExactCharactersWithoutConvertingToString(){
        CharSequence secret=new CharSequence(){
            private final char[] value={' ','A','b','c','d','e','f','g','h','i','j','k',' '};
            public int length(){return value.length;}
            public char charAt(int i){return value[i];}
            public CharSequence subSequence(int a,int b){throw new AssertionError("Unexpected copy");}
            public String toString(){throw new AssertionError("Unexpected immutable secret");}
        };
        assertTrue(BackupPassphrase.valid(secret));
        assertTrue(BackupPassphrase.matches(secret,new StringBuilder(" Abcdefghijk ")));
        assertFalse(BackupPassphrase.matches(secret,new StringBuilder(" abcdefghijk ")));
        assertFalse(BackupPassphrase.matches(secret,new StringBuilder("Abcdefghijk")));
        char[] chars=BackupPassphrase.copy(secret);
        assertEquals(' ',chars[0]);
        assertEquals(' ',chars[chars.length-1]);
        Arrays.fill(chars,'\0');
        assertEquals('A',secret.charAt(1));
    }
    @Test public void boundaries(){
        assertFalse(BackupPassphrase.valid(null));
        assertFalse(BackupPassphrase.valid("12345678901"));
        assertTrue(BackupPassphrase.valid("123456789012"));
        assertTrue(BackupPassphrase.valid(new String(new char[1024])));
        assertFalse(BackupPassphrase.valid(new String(new char[1025])));
        assertFalse(BackupPassphrase.matches(null,""));
    }
}
