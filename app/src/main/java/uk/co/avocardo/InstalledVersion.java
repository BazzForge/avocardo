package uk.co.avocardo;

/** Installed channel is set by the build pipeline, not the update preference. */
final class InstalledVersion {
    private InstalledVersion(){}
    static String display(){return display(BuildConfig.VERSION_NAME,BuildConfig.BETA_BUILD);}
    static String display(String version,boolean beta){return "v"+version+(beta?" Beta":"");}
}
