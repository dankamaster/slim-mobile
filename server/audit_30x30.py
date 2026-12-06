"""30 families x 30 deterministic cases against actual ingest functions.
Each case opens a fresh SQLite DB. Baseline is loaded separately, not patched.
These are offline backend checks, not Android device or live HH acceptance.
"""
import argparse
import importlib.util
import json
from pathlib import Path
import tempfile
import subprocess
import sys

BASE="eb0a5e84859ff57146de60461391f2a904cd24bb"
T=1796470000000
def row(i, **kw):
    r=dict(id=f"{i+1:064x}",case_id=f"JOB-{i}",channel="telegram",stage="notification",at_ms=T+i,evidence="notification")
    r.update(kw)
    return r
def env(*rs): return {"schema":"slim-mobile.events.v1","events":list(rs)}
def check(condition):
    if not condition: raise AssertionError("contract violated")
def reject(fn):
    try: fn()
    except ValueError: return
    raise AssertionError("expected ValueError")
def n(db): return db.execute("SELECT count(*) FROM events").fetchone()[0]
def scenarios(m,db,i,lane):
    r=row(i)
    p=lambda *rs:m.import_payload(db,env(*rs))
    manual=["interview_scheduled","interview_completed","second_stage","offer","hired","rejected"]
    calls=["call_in","call_out","call_missed"]
    if lane==0:
        r["channel"]=["telegram","max"][i%2]; check(p(r)["added"]==1 and n(db)==1)
    elif lane==1:
        r.update(channel=["telegram","max","phone"][i%3],stage=manual[i%6],evidence="manual")
        check(p(r)["added"]==1)
    elif lane==2:
        r.update(channel="phone",stage=calls[i%3],evidence="call_log",duration_s=[0,1,86400,60+i,300+i][i%5])
        check(p(r)["added"]==1)
    elif lane==3:
        bad=[None,[],42,"events",{"events":[]}, {"schema":"slim-mobile.events.v1","events":{} }][i%6]
        reject(lambda:m.import_payload(db,bad));check(n(db)==0)
    elif lane==4:
        e=env(r);e["schema"]=f"slim-mobile.events.v{i+2}";reject(lambda:m.import_payload(db,e))
    elif lane==5:
        r[["body","text","phone","sender","imei","token"][i%6]]=f"synthetic-{i}";reject(lambda:p(r))
    elif lane==6:
        del r[sorted(m.REQUIRED)[i%len(m.REQUIRED)]];reject(lambda:p(r))
    elif lane==7:
        r["id"]=["x"*64,"a"*63,"A"*64,"0"*65,"",i][i%6];reject(lambda:p(r))
    elif lane==8:
        r["case_id"]=["a"*(65+i),"a b","a/b","имя","",i][i%6];reject(lambda:p(r))
    elif lane==9:
        r["channel"]=["email","sms","TELEGRAM","unknown",None,[]][i%6];reject(lambda:p(r))
    elif lane==10:
        r["stage"]=f"unknown_{i}";reject(lambda:p(r))
    elif lane==11:
        r["stage"]=manual[i%6];r["evidence"]=["notification","call_log","unknown"][i%3];reject(lambda:p(r))
    elif lane==12:
        r["at_ms"]=[0,-1-i,4102444800000+i,True,None,str(T+i)][i%6];reject(lambda:p(r))
    elif lane==13:
        r.update(channel="phone",stage=calls[i%3],evidence="call_log",duration_s=[-1-i,86401+i,True,None,"60",1.5][i%6]);reject(lambda:p(r))
    elif lane==14:
        r.update(stage=manual[i%6],evidence="manual",duration_s=i);reject(lambda:p(r))
    elif lane==15:
        r.update(channel="phone",stage="notification",evidence="notification");reject(lambda:p(r))
    elif lane==16:
        check(p(r,r)=={"added":1,"duplicate":1});check(p(r)=={"added":0,"duplicate":1});check(n(db)==1)
    elif lane==17:
        p(r);other=dict(r,at_ms=T+100+i);reject(lambda:p(row(i+100),other));check(n(db)==1)
    elif lane==18:
        bad=row(i+100,phone="synthetic");reject(lambda:p(r,bad));check(n(db)==0)
    elif lane==19:
        rs=[row(i*10+j,case_id=r["case_id"]) for j in range(1+i%5)];p(*rs);check(m.report(db)["distinct_cases"]==1 and n(db)==len(rs))
    elif lane==20:
        a=row(i,stage=manual[i%6],evidence="manual"); b=row(i+100,case_id=a["case_id"],stage=a["stage"],evidence="manual");p(a,b)
        check(m.report(db)["distinct_cases_by_stage"][a["stage"]]==1)
    elif lane==21:
        p(r);m.link(db,r["case_id"],str(100+i));m.link(db,r["case_id"],str(100+i));check(m.report(db)["linked_cases"]==1)
    elif lane==22:
        m.link(db,r["case_id"],str(100+i));reject(lambda:m.link(db,r["case_id"],str(200+i)));check(db.execute("SELECT vacancy_id FROM case_links").fetchone()[0]==str(100+i))
    elif lane==23:
        m.link(db,r["case_id"],str(i+1));check(m.report(db)["linked_cases"]==0);p(r);check(m.report(db)["linked_cases"]==1)
    elif lane==24:
        # Baseline uses json.loads in CLI; new CLI uses strict_loads.
        parse=getattr(m,"strict_loads",json.loads);key=["schema","events","id","case_id","channel"][i%5]
        raw='{"'+key+'":'+str(i)+',"'+key+'":'+str(i+1)+'}';reject(lambda:parse(raw))
    elif lane==25:
        parse=getattr(m,"strict_loads",json.loads);reject(lambda:parse('{"x":'+["NaN","Infinity","-Infinity"][i%3]+',"i":'+str(i)+'}'))
    elif lane==26:
        reject(lambda:m.link(db,[None,i,True][i%3],str(i+1)))
    elif lane==27:
        for j in range(3): p(row(i*10+j,at_ms=T+i+j,stage="interview_completed",evidence="manual"))
        v=m.report_window(db,T+i,T+i+2);check(v["stages"]["interview_completed"]=={"events":2,"cases":2,"linked_vacancies":0})
    elif lane==28:
        a=row(i,stage="offer",evidence="manual");b=row(i+100,stage="offer",evidence="manual");p(a,b)
        for q in (a,b): m.link(db,q["case_id"],str(i+1))
        v=m.report_window(db,T,T+1000);check(v["stages"]["offer"]=={"events":2,"cases":2,"linked_vacancies":1})
    elif lane==29:
        start,end=[(i,i),(i+1,i),(True,T),(0,4102444800001),(None,T)][i%5]
        reject(lambda:m.report_window(db,start,end))
    else: raise AssertionError("unknown lane")

NAMES="notification manual call envelope schema privacy_extra required id case channel stage evidence time duration manual_duration phone_notification duplicate collision atomic case_count stage_count link_repeat link_conflict link_unseen duplicate_json nonfinite_json link_type window_boundary window_vacancy_dedup window_invalid".split()
def run(m,label):
    results=[]
    for lane,name in enumerate(NAMES):
        for i in range(30):
            db=m.connect(":memory:")
            try:
                scenarios(m,db,i,lane);result={"lane":name,"variant":i,"pass":True}
            except Exception as e:
                result={"lane":name,"variant":i,"pass":False,"error":type(e).__name__+": "+str(e)}
            finally: db.close()
            results.append(result)
    summary={"mode":label,"total":len(results),"pass":sum(x["pass"] for x in results),"fail":sum(not x["pass"] for x in results),"lanes":{name:sum(r["pass"] for r in results if r["lane"]==name) for name in NAMES}}
    out=Path("audit-output");out.mkdir(exist_ok=True)
    (out/(label+".json")).write_text(json.dumps({"summary":summary,"results":results},indent=2),encoding="utf-8")
    print(json.dumps(summary,ensure_ascii=False),flush=True)
    return summary

def main():
    parser=argparse.ArgumentParser();parser.add_argument("--baseline",action="store_true");a=parser.parse_args()
    import ingest
    if a.baseline:
        with tempfile.TemporaryDirectory() as d:
            old=Path(d)/"old_ingest.py";old.write_bytes(subprocess.check_output(["git","show",BASE+":server/ingest.py"]))
            spec=importlib.util.spec_from_file_location("baseline_ingest",old);m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m);run(m,"baseline")
    result=run(ingest,"current")
    return 0 if result["total"]==900 and result["fail"]==0 else 1
if __name__=="__main__": sys.exit(main())
