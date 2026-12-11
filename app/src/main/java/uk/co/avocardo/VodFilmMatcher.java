package uk.co.avocardo;

import java.util.*;
import java.text.Normalizer;
import java.util.regex.Pattern;
import java.util.regex.Matcher;

/** VOD films only: exact observed title first, one explicit provider-prefix fallback. */
final class VodFilmMatcher {
    private static final Pattern QUALITY=Pattern.compile("(?i)^(?:4K|UHD|FHD|HD|8K|2160P|1080P|720P|EN)\\s+[-–—]\\s+(.+)$");
    static String fallback(String title) {
        Matcher m=QUALITY.matcher(title.trim());
        if(!m.matches())return title;
        String cleaned=m.group(1).trim();
        // Do not recursively strip stacked or ambiguous prefixes.
        return cleaned.isEmpty()||QUALITY.matcher(cleaned).matches()?title:cleaned;
    }
    private static String norm(String s) {
        return Normalizer.normalize(s==null?"":s,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]","");
    }
    static boolean exact(String a,String b){return !norm(a).isEmpty()&&norm(a).equals(norm(b));}
    static final class Hit {
        final int id; final String title,original;
        Hit(int id,String title,String original){this.id=id;this.title=title;this.original=original;}
        boolean matches(String q){return exact(q,title)||exact(q,original);}
    }
    static final class Detail<T> {
        final Hit hit; final String date; final int runtime; final T payload;
        Detail(Hit hit,String date,int runtime,T payload){this.hit=hit;this.date=date;this.runtime=runtime;this.payload=payload;}
    }
    interface Provider<T> {
        // null means incomplete/ambiguous search, never "no hits".
        List<Hit> search(String title,int year)throws Exception;
        Detail<T> detail(int id)throws Exception;
    }
    static <T> T select(String raw,int year,long duration,Provider<T> provider)throws Exception {
        if(year<1900||year>2099||duration<=0||norm(raw).isEmpty())return null;
        String q=raw;
        for(int attempt=0;attempt<2;attempt++){
            List<Hit> hits=provider.search(q,year);
            if(hits==null)return null;
            Set<Integer> ids=new LinkedHashSet<>();
            for(Hit h:hits)if(h!=null&&h.matches(q)){
                if(h.id<=0)return null;
                ids.add(h.id);
            }
            if(ids.isEmpty()){
                String cleaned=fallback(raw);
                if(attempt!=0||cleaned.equals(raw)||exact(raw,cleaned))return null;
                q=cleaned;continue;
            }
            if(ids.size()>5)return null;
            T match=null;boolean found=false;
            for(int id:ids){
                Detail<T> d=provider.detail(id);
                if(d==null||d.hit==null||d.hit.id!=id)return null;
                if(!d.hit.matches(q)||d.date==null||!d.date.startsWith(year+"-")||d.runtime<=0||Math.abs(d.runtime-duration/60000.0)>12)continue;
                if(found||d.payload==null)return null;
                found=true;match=d.payload;
            }
            // Exact search hits that fail detail validation must not trigger fallback.
            return match;
        }
        return null;
    }
}
