package ru.ant16300.moeavto;

import android.content.Context;

/** Enabled only in explicitly selected review builds until distribution rights are cleared. */
final class PhotoBackground {
    private PhotoBackground(){}
    static PhotoSupport.BackgroundRemover create(Context context){
        return new PilotBackgroundRemover(context);
    }
}
