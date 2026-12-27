package uk.co.avocardo;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.os.Handler;
import android.os.Looper;

/** OS-scheduled update metadata checks only; no download or installation. */
public final class UpdateCheckJob extends JobService {
    private final Handler main=new Handler(Looper.getMainLooper());
    private Thread worker;
    private JobParameters active;
    @Override public boolean onStartJob(JobParameters params){
        if(!UpdateAlerts.enabled(this)||!UpdateAlerts.canPost(this))return false;
        if(worker!=null)worker.interrupt();
        active=params;
        final boolean includeBeta=UpdateAlerts.betaEnabled(this);
        worker=new Thread(()->{
            GitHubUpdates.Candidate found=null;
            try{found=GitHubUpdates.check(BuildConfig.VERSION_NAME,BuildConfig.VERSION_CODE,false,includeBeta);}
            catch(Exception unavailable){/* Retry at the next normal OS check. */}
            if(Thread.currentThread().isInterrupted())return;
            final GitHubUpdates.Candidate candidate=found;
            main.post(()->{
                if(active!=params)return;
                active=null;worker=null;
                try{if(includeBeta==UpdateAlerts.betaEnabled(this))UpdateAlerts.offer(this,candidate);}
                finally{jobFinished(params,false);}
            });
        },"avocardo-update-check");
        worker.start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters params){
        if(active==params){active=null;if(worker!=null){worker.interrupt();worker=null;}}
        return false;
    }
    @Override public void onDestroy(){
        active=null;if(worker!=null){worker.interrupt();worker=null;}
        main.removeCallbacksAndMessages(null);super.onDestroy();
    }
}
