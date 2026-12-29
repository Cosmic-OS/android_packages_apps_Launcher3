package com.google.android.libraries.launcherclient;

import android.os.Bundle;

/** What the Google app offers a home screen. The order is part of the interface, and so are the calls nobody makes. */
interface ILauncherOverlay {

    oneway void startScroll();

    oneway void onScroll(in float progress);

    oneway void endScroll();

    /** Of the first versions, which took other arguments. */
    oneway void windowAttached();

    oneway void windowDetached(in boolean isChangingConfigurations);

    oneway void closeOverlay(in int flags);

    oneway void onPause();

    oneway void onResume();

    oneway void openOverlay(in int flags);

    oneway void requestVoiceDetection(in boolean start);

    String getVoiceSearchLanguage();

    boolean isVoiceDetectionRunning();

    boolean hasOverlayContent();

    /** The callback is an ILauncherOverlayCallback. */
    oneway void windowAttached2(in Bundle bundle, IBinder callback);

    oneway void unusedMethod();

    oneway void setActivityState(in int flags);
}
