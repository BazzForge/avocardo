package uk.co.avocardo;

/** Geometry and focus policy shared by the TV-only dialogs and isolated JVM tests. */
final class TvDialogPolicy {
    private TvDialogPolicy(){}
    static int[] bounds(int width,int height,float density){return bounds(width,height,density,true);}
    static int[] bounds(int width,int height,float density,boolean tv){
        if(width<=0||height<=0||!(density>0)||!Float.isFinite(density))throw new IllegalArgumentException("Invalid viewport");
        // Leave an overscan margin on every edge. Never impose a minimum larger than the display.
        int w=Math.max(1,Math.min((int)(width*(tv?0.88:0.96)),Math.round((tv?760:560)*density)));
        int h=Math.max(1,Math.min((int)(height*(tv?0.86:0.94)),Math.round((tv?600:820)*density)));
        return new int[]{w,h};
    }
    // Each row is [view ID, up ID, down ID]. NO_ID preserves normal platform search.
    static int[][] vertical(int[] body,int cancel,int positive,boolean positiveEnabled){
        int n=body.length;
        int[][] links=new int[n+1+(positiveEnabled?1:0)][3];
        for(int i=0;i<n;i++)links[i]=new int[]{body[i],i==0?-1:body[i-1],i==n-1?cancel:body[i+1]};
        links[n]=new int[]{cancel,n==0?-1:body[n-1],-1};
        if(positiveEnabled)links[n+1]=new int[]{positive,n==0?-1:body[n-1],-1};
        return links;
    }
    static int initial(int[] body,int cancel,boolean preferForm){
        return preferForm&&body.length>0?body[0]:cancel;
    }
}
