package uk.co.avocardo;
final class TvLicenceScroll {
    private TvLicenceScroll(){}
    static int target(int current,int viewport,int content,int direction,boolean page){
        int max=Math.max(0,content-Math.max(0,viewport));
        int start=Math.max(0,Math.min(current,max));
        if(viewport<=0||direction==0)return start;
        int step=Math.max(1,(int)(viewport*(page?0.85:0.22)));
        long next=(long)start+(direction>0?step:-step);
        return (int)Math.max(0,Math.min(max,next));
    }
}
