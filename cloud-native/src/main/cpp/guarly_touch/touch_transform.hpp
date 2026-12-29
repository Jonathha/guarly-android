#pragma once
#include <linux/input.h>
#include <algorithm>
#include <cmath>
#include <cstdint>
#include <map>
#include <set>
#include <climits>
#include <stdexcept>
#include <utility>
#include <vector>
namespace gt {
struct Event { unsigned short type, code; int value; int64_t micros=0; };
struct Profile { int rotation=0,zone=1; float focusX=0,focusY=0,radiusX=0,radiusY=0; bool acceleration=false; };
struct Axis { int code, low, high; };
// User gains are in display axes; the worker forwards physical MT axes.
inline std::pair<float,float> raw_gains(float x,float y,int rotation) {
    return (rotation==1||rotation==3)?std::make_pair(y,x):std::make_pair(x,y);
}
class Transform {
    struct Slot { int id=-1, sent=-1, anchorX=0, anchorY=0; bool restart=false;
        std::vector<int> v; std::vector<bool> known; bool eligible=true;
        int previousX=0,previousY=0; double outputX=0,outputY=0; int64_t previousMicros=0; };
    std::vector<Axis> axes_; std::vector<Slot> slots_;
    std::map<int,int> pendingKeys_;
    std::vector<int> keys_;
    int current_=0, xi_=-1, yi_=-1; float gx_, gy_; int maxTracking_; Profile profile_;
    int axisIndex(int code) const { for(size_t i=0;i<axes_.size();++i) if(axes_[i].code==code) return int(i); return -1; }
    bool eligible(const Slot& s) const {
        double x=(double(s.anchorX)-axes_[xi_].low)/(double(axes_[xi_].high)-axes_[xi_].low);
        double y=(double(s.anchorY)-axes_[yi_].low)/(double(axes_[yi_].high)-axes_[yi_].low);
        switch(profile_.rotation) {
            case 1: {double old=x;x=y;y=1-old;break;}
            case 2: x=1-x;y=1-y;break;
            case 3: {double old=x;x=1-y;y=old;break;}
            default: break;
        }
        if(profile_.zone==0)return x<0.5;
        if(profile_.zone==2)return x>=0.5;
        if(profile_.zone==3){double dx=(x-profile_.focusX)/profile_.radiusX,dy=(y-profile_.focusY)/profile_.radiusY;return dx*dx+dy*dy<=1;}
        return true;
    }
    void beginSlot(Slot& s,int64_t micros) const {
        s.anchorX=s.previousX=s.v[xi_];s.anchorY=s.previousY=s.v[yi_];
        s.outputX=s.anchorX;s.outputY=s.anchorY;s.previousMicros=micros;
        s.eligible=eligible(s);
    }
    void positions(std::vector<Event>& out,Slot&s,int64_t micros) const {
        if(s.eligible) {
            double dx=double(s.v[xi_])-s.previousX,dy=double(s.v[yi_])-s.previousY;
            // Velocity in normalized screen lengths per second, derived solely from real motion.
            // Missing, repeated or coarse timestamps retain configured gain without extra acceleration.
            double extra=0;
            if(profile_.acceleration&&s.previousMicros>0&&micros>s.previousMicros) {
                double seconds=double(micros-s.previousMicros)/1000000.0;
                double nx=dx/(double(axes_[xi_].high)-axes_[xi_].low);
                double ny=dy/(double(axes_[yi_].high)-axes_[yi_].low);
                extra=std::min(1.0,std::hypot(nx,ny)/seconds);
            }
            // Integrate only actual per-contact motion. Clamp the accumulated
            // output each frame so reversing immediately leaves a saturated
            // edge, instead of requiring the finger to undo hidden overshoot.
            s.outputX=std::clamp(s.outputX+dx*std::min(5.0,1+(double(gx_)-1)*(1+extra)),double(axes_[xi_].low),double(axes_[xi_].high));
            s.outputY=std::clamp(s.outputY+dy*std::min(5.0,1+(double(gy_)-1)*(1+extra)),double(axes_[yi_].low),double(axes_[yi_].high));
            s.previousX=s.v[xi_];s.previousY=s.v[yi_];s.previousMicros=micros;
        }
        for(size_t j=0;j<axes_.size();++j) {
            int v=s.v[j];
            if(s.eligible&&int(j)==xi_)v=int(std::llround(s.outputX));
            if(s.eligible&&int(j)==yi_)v=int(std::llround(s.outputY));
            out.push_back({EV_ABS,static_cast<unsigned short>(axes_[j].code),v});
        }
    }
public:
    Transform(int count,std::vector<Axis> axes,std::vector<int> keys,float x,float y,int maxTracking=INT_MAX,Profile profile={}):axes_(std::move(axes)),keys_(std::move(keys)),gx_(x),gy_(y),maxTracking_(maxTracking),profile_(profile) {
        if(profile.rotation<0||profile.rotation>3||profile.zone<0||profile.zone>3)throw std::invalid_argument("zone");
        if(profile.zone==3&&(!std::isfinite(profile.focusX)||!std::isfinite(profile.focusY)||!std::isfinite(profile.radiusX)||!std::isfinite(profile.radiusY)||profile.focusX<0||profile.focusX>1||profile.focusY<0||profile.focusY>1||profile.radiusX<=0||profile.radiusX>1||profile.radiusY<=0||profile.radiusY>1))throw std::invalid_argument("focus");
        if(maxTracking_<0||count<1||count>32||!std::isfinite(x)||!std::isfinite(y)||x<1||x>5||y<1||y>5) throw std::invalid_argument("profile");
        xi_=axisIndex(ABS_MT_POSITION_X); yi_=axisIndex(ABS_MT_POSITION_Y);
        if(xi_<0||yi_<0) throw std::invalid_argument("axes");
        std::set<int> axisCodes;
        for(auto&a:axes_) if(a.code<ABS_MT_TOUCH_MAJOR||a.code>ABS_MT_TOOL_Y||a.code==ABS_MT_TRACKING_ID||!axisCodes.insert(a.code).second||a.high<a.low||((a.code==ABS_MT_POSITION_X||a.code==ABS_MT_POSITION_Y)&&a.high==a.low)) throw std::invalid_argument("axis");
        slots_.resize(size_t(count)); for(auto&s:slots_) { for(auto&a:axes_) { if(a.high<a.low) throw std::invalid_argument("axis"); s.v.push_back(a.low); s.known.push_back(false); } }
    }
    bool seed(int slot,int code,int v) {int i=axisIndex(code);if(slot<0||size_t(slot)>=slots_.size()||i<0)return false;slots_[slot].v[i]=std::clamp(v,axes_[i].low,axes_[i].high);slots_[slot].known[i]=true;return true;}
    bool setCurrent(int slot) {if(slot<0||size_t(slot)>=slots_.size())return false;current_=slot;return true;}
    bool feed(Event e,std::vector<Event>& out) {
        out.clear();
        if(e.type==EV_SYN) {
            if(e.code!=SYN_REPORT)return false;
            std::set<int> ids;
            for(auto&s:slots_) if(s.id>=0) {
                if(!ids.insert(s.id).second||!std::all_of(s.known.begin(),s.known.end(),[](bool v){return v;})) return false;
            }
            for(auto&kv:pendingKeys_) out.push_back({EV_KEY,static_cast<unsigned short>(kv.first),kv.second});
            pendingKeys_.clear();
            for(size_t i=0;i<slots_.size();++i) {
                auto&s=slots_[i];if(s.id<0&&s.sent<0)continue;
                out.push_back({EV_ABS,ABS_MT_SLOT,int(i)});
                if(s.sent>=0&&(s.id<0||s.restart||s.sent!=s.id)) {
                    if(s.id<0)positions(out,s,e.micros);
                    out.push_back({EV_ABS,ABS_MT_TRACKING_ID,-1});s.sent=-1;
                }
                if(s.id>=0) {
                    if(s.sent<0) {beginSlot(s,e.micros);s.sent=s.id;out.push_back({EV_ABS,ABS_MT_TRACKING_ID,s.id});}
                    positions(out,s,e.micros);
                }
                s.restart=false;
            }
            out.push_back({EV_SYN,SYN_REPORT,0}); return true;
        }
        if(e.type==EV_KEY) {
            if(std::find(keys_.begin(),keys_.end(),e.code)==keys_.end()||e.value<0||e.value>1)return false;
            pendingKeys_[e.code]=e.value;return true;
        }
        if(e.type==EV_MSC)return e.code==MSC_TIMESTAMP;
        if(e.type!=EV_ABS)return false;
        if(e.code==ABS_MT_SLOT)return setCurrent(e.value);
        auto&s=slots_[current_];
        if(e.code==ABS_MT_TRACKING_ID) {
            if(e.value < -1||e.value>maxTracking_)return false;
            if(s.id!=e.value) {if(e.value>=0)s.restart=true;s.id=e.value;} return true;
        }
        int i=axisIndex(e.code); if(i>=0){s.v[i]=std::clamp(e.value,axes_[i].low,axes_[i].high);s.known[i]=true;return true;}
        return e.code==ABS_X||e.code==ABS_Y||e.code==ABS_PRESSURE||e.code==ABS_TOOL_WIDTH||e.code==ABS_DISTANCE;
    }
    std::vector<Event> release() const {
        std::vector<Event> out;
        for(int k:keys_)out.push_back({EV_KEY,static_cast<unsigned short>(k),0});
        for(size_t i=0;i<slots_.size();++i)if(slots_[i].sent>=0){out.push_back({EV_ABS,ABS_MT_SLOT,int(i)});out.push_back({EV_ABS,ABS_MT_TRACKING_ID,-1});}
        out.push_back({EV_SYN,SYN_REPORT,0}); return out;
    }
};
}
