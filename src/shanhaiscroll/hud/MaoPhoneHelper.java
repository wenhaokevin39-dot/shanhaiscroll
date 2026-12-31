package shanhaiscroll.hud;

import net.minecraft.client.Minecraft;

/**
 * Isolated MaoPhone camera-active guard helper so HudAdapter never eagerly
 * links com.dricetea.rfm.* classes when maophone_trial is absent.
 */
public final class MaoPhoneHelper {
    private MaoPhoneHelper() {
    }

    public static boolean isCameraActive() {
        Minecraft mc = Minecraft.m_91087_();
        if (mc == null || mc.f_91074_ == null || mc.f_91080_ != null) {
            return false;
        }
        com.dricetea.rfm.bd.e data = com.dricetea.rfm.bc.a.a(mc.f_91074_);
        return data != null && data.jd() != null;
    }
}
