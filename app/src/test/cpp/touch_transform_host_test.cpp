#include "../../../../cloud-native/src/main/cpp/guarly_touch/touch_transform.hpp"
#include <cassert>
#include <iostream>
#include <limits>
using namespace gt;

static int value(const std::vector<Event>& events,int code,int slot=0){
    int current=0;
    for(const auto& e:events){
        if(e.type==EV_ABS&&e.code==ABS_MT_SLOT)current=e.value;
        else if(e.type==EV_ABS&&e.code==code&&current==slot)return e.value;
    }
    return -99999;
}
static bool has(const std::vector<Event>& events,int type,int code,int val){
    return std::any_of(events.begin(),events.end(),[&](const Event& e){return e.type==type&&e.code==code&&e.value==val;});
}
static void set(Transform& t,int code,int x,std::vector<Event>& out){
    assert(t.feed({EV_ABS,static_cast<unsigned short>(code),x},out));
}
static void contact(Transform& t,int slot,int id,int x,int y,std::vector<Event>& out){
    set(t,ABS_MT_SLOT,slot,out);
    if(id>=-1)set(t,ABS_MT_TRACKING_ID,id,out);
    set(t,ABS_MT_POSITION_X,x,out);
    set(t,ABS_MT_POSITION_Y,y,out);
}
static void frame(Transform& t,std::vector<Event>& out,int64_t micros=0){
    assert(t.feed({EV_SYN,SYN_REPORT,0,micros},out));
    assert(!out.empty()&&out.back().type==EV_SYN&&out.back().code==SYN_REPORT);
}
static void xy(const std::vector<Event>& out,int x,int y,int slot=0){
    assert(value(out,ABS_MT_POSITION_X,slot)==x&&value(out,ABS_MT_POSITION_Y,slot)==y);
}
static std::vector<Axis> ranges(){return {{ABS_MT_POSITION_X,0,1000},{ABS_MT_POSITION_Y,0,1000}};}

static void gainAndSaturation(){
    std::vector<Event> out;
    Transform t(1,ranges(),{},2,3);
    contact(t,0,1,100,100,out);frame(t,out);xy(out,100,100);
    contact(t,0,-2,150,160,out);frame(t,out);xy(out,200,280);
    contact(t,0,-2,900,900,out);frame(t,out);xy(out,1000,1000);
    contact(t,0,-2,899,898,out);frame(t,out);xy(out,998,994);
    contact(t,0,-2,0,0,out);frame(t,out);xy(out,0,0);
    contact(t,0,-2,1,2,out);frame(t,out);xy(out,2,6);
    auto release=t.release();assert(value(release,ABS_MT_TRACKING_ID)==-1);
}
static void maxGainAndNoMotion(){
    std::vector<Event> out;
    Transform t(1,ranges(),{},5,5);
    contact(t,0,1,500,500,out);frame(t,out);xy(out,500,500);
    contact(t,0,-2,1000,0,out);frame(t,out);xy(out,1000,0);
    frame(t,out);xy(out,1000,0); // no delta -> no invented displacement
    contact(t,0,-2,999,1,out);frame(t,out);xy(out,995,5);
    contact(t,0,-2,0,1000,out);frame(t,out);xy(out,0,1000);
    contact(t,0,-2,1,999,out);frame(t,out);xy(out,5,995);
    contact(t,0,-1,1,999,out);frame(t,out);xy(out,5,995);assert(has(out,EV_ABS,ABS_MT_TRACKING_ID,-1));
    contact(t,0,2,600,400,out);frame(t,out);xy(out,600,400); // reset saturation on slot reuse
}
static void identityAndWideAxes(){
    std::vector<Event> out;
    std::vector<Axis> axes={{ABS_MT_POSITION_X,std::numeric_limits<int>::min(),std::numeric_limits<int>::max()},
                           {ABS_MT_POSITION_Y,-100,200}};
    for(bool acceleration:{false,true}){
        Profile p{};p.acceleration=acceleration;
        Transform t(1,axes,{},1,1,100,p);
        contact(t,0,1,0,0,out);frame(t,out,1000000);xy(out,0,0);
        contact(t,0,-2,std::numeric_limits<int>::max(),200,out);frame(t,out,1010000);xy(out,std::numeric_limits<int>::max(),200);
        contact(t,0,-2,std::numeric_limits<int>::min(),-100,out);frame(t,out,1020000);xy(out,std::numeric_limits<int>::min(),-100);
        contact(t,0,-1,0,10,out);frame(t,out,1030000);xy(out,0,10);assert(has(out,EV_ABS,ABS_MT_TRACKING_ID,-1));
        contact(t,0,2,42,-7,out);frame(t,out,1040000);xy(out,42,-7);
    }
}
static void accelerationTimestamps(){
    std::vector<Event> out;
    Profile p{};p.acceleration=true;
    Transform t(1,ranges(),{},2,3,100,p);
    contact(t,0,1,100,100,out);frame(t,out,1000000);xy(out,100,100);
    contact(t,0,-2,110,100,out);frame(t,out,1010000);xy(out,130,100); // normalized speed 1 -> 3x
    contact(t,0,-2,120,100,out);frame(t,out,1010000);xy(out,150,100); // repeated timestamp -> 2x
    contact(t,0,-2,130,100,out);frame(t,out,900000);xy(out,170,100); // regression -> 2x
    contact(t,0,-2,140,100,out);frame(t,out,0);xy(out,190,100);
    contact(t,0,-2,140,110,out);frame(t,out,1020000);xy(out,190,130); // missing prior timestamp -> configured Y
    frame(t,out,1030000);xy(out,190,130);
    Transform cap(1,ranges(),{},5,5,100,p);
    contact(cap,0,1,100,100,out);frame(cap,out,1000000);
    contact(cap,0,-2,110,110,out);frame(cap,out,1000001);xy(out,150,150);
}
static void multiContactAndZones(){
    std::vector<Event> out;
    Profile p{};p.zone=0;
    Transform t(2,ranges(),{},2,3,100,p);
    contact(t,0,1,100,100,out);contact(t,1,2,700,200,out);frame(t,out);xy(out,100,100,0);xy(out,700,200,1);
    contact(t,0,-2,200,110,out);contact(t,1,-2,800,210,out);frame(t,out);xy(out,300,130,0);xy(out,800,210,1);
    // Crossing zone boundary does not switch mode halfway through a real touch.
    contact(t,0,-2,600,200,out);contact(t,1,-2,400,300,out);frame(t,out);xy(out,1000,400,0);xy(out,400,300,1);
    contact(t,0,-1,600,200,out);frame(t,out);assert(has(out,EV_ABS,ABS_MT_TRACKING_ID,-1));
    contact(t,0,3,700,200,out);frame(t,out);xy(out,700,200,0);
    contact(t,0,-2,800,210,out);frame(t,out);xy(out,800,210,0);
    assert(!t.feed({EV_SYN,SYN_DROPPED,0},out));
}
static void landscapeAndFocus(){
    std::vector<Event> out;
    for(int rotation=0;rotation<4;rotation++){
        const auto gains=raw_gains(2,3,rotation); // same helper used by runOwned
        assert(gains.first==(rotation%2?3:2)&&gains.second==(rotation%2?2:3));
        Profile p{};p.rotation=rotation;p.zone=0;
        Transform t(2,ranges(),{},gains.first,gains.second,100,p);
        // Choose starts mapping to screen left/right for each orientation.
        int leftX=rotation==2?700:100,leftY=rotation==3?700:100;
        int rightX=rotation==2?100:700,rightY=rotation==3?100:700;
        contact(t,0,1,leftX,leftY,out);contact(t,1,2,rightX,rightY,out);frame(t,out);
        contact(t,0,-2,leftX+10,leftY+20,out);contact(t,1,-2,rightX+10,rightY+20,out);frame(t,out);
        xy(out,leftX+10*int(gains.first),leftY+20*int(gains.second),0);
        xy(out,rightX+10,rightY+20,1);
    }
    Profile p{};p.rotation=1;p.zone=3;p.focusX=.2f;p.focusY=.9f;p.radiusX=.1f;p.radiusY=.1f;
    auto gains=raw_gains(2,3,p.rotation);
    Transform focus(2,ranges(),{},gains.first,gains.second,100,p);
    contact(focus,0,1,100,200,out);contact(focus,1,2,600,600,out);frame(focus,out);
    contact(focus,0,-2,120,220,out);contact(focus,1,-2,620,620,out);frame(focus,out);
    xy(out,160,240,0);xy(out,620,620,1);
}
int main(){
    gainAndSaturation();maxGainAndNoMotion();identityAndWideAxes();accelerationTimestamps();multiContactAndZones();landscapeAndFocus();
    std::cout<<"PASS Transform: immediate clamp reversal, 1x exact, 5x cap, no motion, reuse, multi-touch zones, asymmetric rotation and acceleration timestamps\n";
}
