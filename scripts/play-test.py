import json,sys,threading,time,random,http.client,os,math
# Pretend phones that join the TV's games and play them, over the network as real ones do.
# python3 scripts/play-test.py <code> <game> <phones> [<watching>]   (T: seconds, OUT: where the results go)
code,game,n=sys.argv[1],sys.argv[2],int(sys.argv[3]); W=int(sys.argv[4]) if len(sys.argv)>4 else 0
NAMES=["Yousuf","Maryam","عبدالله","Omar","Sara","خالد","Noor","Ali","Hessa","Rashid","Layla","Saif","Mona","Hamad","Dana","Zayed","Amna","Fahad","Salem","Reem"]; FACES="🦁 🐱 🐼 🦊 🐸 🐵 🐯 🐨 🐙 🦄 🐧 🐢 🦉 🐳 🐝 🦋 🐰 🐻 🐮 🐷".split()
OUT=os.environ.get("OUT","."); views={}; errs=[]; lock=threading.Lock(); lived=0
def req(c,m,p,key="-",body=None):
    c.request(m,p,json.dumps(body) if body is not None else None,{"X-Key":key}); r=c.getresponse(); b=r.read(); return r.status,r.getheader("Content-Type"),b,r
class P:
    def __init__(s,i,w): s.i=i; s.w=w; s.n=0; s.c=http.client.HTTPConnection("127.0.0.1",8687,timeout=40); s.c2=http.client.HTTPConnection("127.0.0.1",8687,timeout=40); s.taps=0
    def send(s,type,data=None):
        s.n+=1; st,_,b,_=req(s.c2,"POST","/game/input",s.key,{"n":s.n,"list":[{"type":type,"data":data}]})
        if st!=200: errs.append((type,st,b[:80]))
    def go(s):
        st,_,b,_=req(s.c,"POST","/game/join","-",{"code":code,"name":NAMES[s.i%20],"face":FACES[s.i%20],"device":f"dev{s.i}{random.random()}","watch":s.w})
        j=json.loads(b); 
        if st!=200: errs.append(("join",st,b)); return
        s.key=j["key"]; s.id=j["id"]; v=0; done=None
        threading.Thread(target=s.live,daemon=True).start()
        if s.w: threading.Thread(target=s.screen,daemon=True).start()
        while True:
            try: st,_,b,_=req(s.c,"GET",f"/game/state?v={v}",s.key)
            except Exception as e: errs.append(("state",str(e))); return
            if st!=200: errs.append(("state",st,b)); return
            j=json.loads(b); v=j["v"]; x={**j["s"],**(j.get("me") or {})}
            if x["view"]=="closed": return
            with lock: views.setdefault(x["view"],x)
            k=json.dumps([x.get("view"),x.get("key"),x.get("i"),x.get("turn"),x.get("n"),x.get("go"),x.get("talk"),len(x.get("players") or []) if x["view"]=="lobby" else 0])
            if k!=done:
                done=k
                try: s.act(x)
                except Exception as e: errs.append(("act",x["view"],repr(e)))
    def live(s):
        global lived
        c=http.client.HTTPConnection("127.0.0.1",8687,timeout=60); c.request("GET","/game/live",headers={"X-Key":s.key}); r=c.getresponse(); f=0
        try:
            while True:
                l=r.readline()
                if not l: return
                if l[:1] in b"FL": f+=1; json.loads(l[1:]); lived+=1
                if s.i==0 and l[:1]==b"F": s.last=l
        except Exception as e: pass
    def screen(s):
        c=http.client.HTTPConnection("127.0.0.1",8687,timeout=60); v=0; k=0
        while True:
            try: st,t,b,r=req(c,"GET",f"/game/screen?v={v}",s.key)
            except Exception: return
            if st!=200: return
            if t.startswith("image"): v=int(r.getheader("X-V")); k+=1; open(f"{OUT}/mirror.jpg","wb").write(b); s.pics=k
    def later(s,d,*a): threading.Timer(d,lambda: s.send(*a)).start()
    def act(s,x):
        if s.w: 
            if random.random()<.3: s.send("wow",random.choice(["👏","😂","🔥"]))
            return
        v=x["view"]; d=random.uniform(.3,1.5)
        if v=="lobby" and x.get("host")==s.id and len(x["players"])>=n and game!="-": s.later(.5,"start",game)
        elif v=="choice" and x.get("picked") is None and x.get("options"): s.later(d,"answer",{"i":x.get("i"),"n":random.randrange(len(x["options"])) if "n" not in x["options"][0] else random.choice(x["options"])["n"],"left":10})
        elif v=="pads" and x.get("go"): r=list(x["row"]); r=r if random.random()<.7 else r[:-1]+[(r[-1]+1)%4]; s.later(d+.5,"row",{"i":x["i"],"row":r,"ms":int(d*1000)})
        elif v=="tap": s.later(max(0,x["at"]/1000-time.time())+d/3,"hit",{"i":x["i"],"ms":int(d*333)})
        elif v=="number": s.later(d,"number",{"i":x["i"],"v":random.randrange(5,40)})
        elif v=="vote": s.later(d,"vote",{"i":x["i"],"who":random.choice([p for p in x["players"] if p["id"]!=s.id])["id"]})
        elif v=="write": s.later(d,"write",{"i":x["i"],"text":random.choice(["a camel","my uncle","الشاي","coffee beans","a big hat"])})
        elif v=="secret" and x.get("talk"): s.later(4+d,"ready",x["i"])
        elif v=="pick": s.later(d,"pick",{"turn":x["turn"],"n":random.randrange(3)})
        elif v=="draw": threading.Thread(target=s.draw,daemon=True).start()
        elif v=="guess": s.word=None; s.later(2+d*2,"guess",{"turn":x["turn"],"text":random.choice(["camel","cat","house"])})
        elif v=="pull" and x.get("go"): threading.Thread(target=s.pull,args=(x["i"],),daemon=True).start()
        elif v=="jump": threading.Thread(target=s.jump,daemon=True).start()
        elif v=="joy": 
            if not getattr(s,"joys",False): s.joys=True; threading.Thread(target=s.joy,daemon=True).start()
        elif v=="roll": s.later(.4,"roll",{"n":x["n"]})
        elif v=="piece": s.later(.4,"piece",{"n":x["n"],"piece":random.choice(x["options"])})
    def draw(s):
        for k in range(7):
            c=random.randrange(16); a=random.uniform(200,800); b=random.uniform(200,550); r=random.uniform(40,170); p=[]
            for q in range(41): p+= [round(a+r*math.cos(q/40*6.3)),round(b+r*math.sin(q/40*6.3)*.8)]
            for q in range(0,82,20): s.send("ink",{"new":1 if q==0 else 0,"c":c,"w":random.randrange(1,3),"p":p[q:q+20]}); time.sleep(.05)
            if k%2: s.send("fill",{"at":[a,b],"c":random.randrange(16)})
            if k==4: s.send("undo"); s.send("redo")
            time.sleep(.2)
    def pull(s,i):
        k=0; t=time.time()
        while time.time()-t<25: k+=random.randrange(1,3)+ (1 if s.i%2 else 0); s.send("pull",{"i":i,"n":k}); time.sleep(.25)
    def jump(s):
        t=time.time()
        while time.time()-t<60: s.send("jump",{"at":int(time.time()*1000)}); time.sleep(random.uniform(.8,1.6))
    def joy(s):
        t=time.time()
        while time.time()-t<200:
            a=random.uniform(0,6.3); s.send("joy",{"x":round(math.cos(a),2),"y":round(math.sin(a),2)}); 
            if random.random()<.3: s.send("act")
            time.sleep(random.uniform(.2,.6))
ps=[P(i,i>=n) for i in range(n+W)]
for p in ps: threading.Thread(target=p.go,daemon=True).start(); time.sleep(.12)
T=float(os.environ.get("T","20")); t0=time.time()
while time.time()-t0<T: time.sleep(.3)
json.dump(views,open(f"{OUT}/views.json","w"),ensure_ascii=False,indent=1)
print(f"SIM {game} n={n} views={list(views)} live={lived} errs={errs[:6]} pics={[getattr(p,'pics',0) for p in ps if p.w]}")
