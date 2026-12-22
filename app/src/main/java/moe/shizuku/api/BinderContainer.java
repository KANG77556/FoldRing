package moe.shizuku.api;

import android.os.IBinder;
import android.os.Parcel;
import android.os.Parcelable;

/** Shizuku가 보내는 연결 하나를 담는 그릇. Shizuku가 이 이름으로 찾으므로 패키지와 이름을 바꾸면 안 된다. */
public class BinderContainer implements Parcelable {
    public final IBinder binder;
    private BinderContainer(Parcel in) { binder = in.readStrongBinder(); }
    @Override public int describeContents() { return 0; }
    @Override public void writeToParcel(Parcel out, int flags) { out.writeStrongBinder(binder); }
    public static final Creator<BinderContainer> CREATOR = new Creator<BinderContainer>() {
        @Override public BinderContainer createFromParcel(Parcel in) { return new BinderContainer(in); }
        @Override public BinderContainer[] newArray(int n) { return new BinderContainer[n]; }
    };
}
