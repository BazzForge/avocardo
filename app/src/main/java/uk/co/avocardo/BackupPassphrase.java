package uk.co.avocardo;

/** Keep password validation and copying on mutable character sequences. */
final class BackupPassphrase {
    private BackupPassphrase(){}
    static boolean valid(CharSequence value){
        return value!=null&&value.length()>=12&&value.length()<=1024;
    }
    static boolean matches(CharSequence a,CharSequence b){
        if(a==null||b==null||a.length()!=b.length())return false;
        int difference=0;
        for(int i=0;i<a.length();i++)difference|=a.charAt(i)^b.charAt(i);
        return difference==0;
    }
    static char[] copy(CharSequence value){
        if(!valid(value))throw new IllegalArgumentException("Invalid passphrase length");
        char[] chars=new char[value.length()];
        for(int i=0;i<chars.length;i++)chars[i]=value.charAt(i);
        return chars;
    }
}
