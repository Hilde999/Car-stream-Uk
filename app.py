import os, sqlite3, secrets, time, re, math
from pathlib import Path
from functools import wraps
from flask import Flask, request, session, jsonify, render_template, g, Response, abort
from werkzeug.security import generate_password_hash, check_password_hash

app = Flask(__name__)
app.config.update(SECRET_KEY=os.environ.get("SECRET_KEY") or secrets.token_hex(32),
                  SESSION_COOKIE_HTTPONLY=True, SESSION_COOKIE_SAMESITE="Strict",
                  SESSION_COOKIE_SECURE=os.environ.get("HTTPS", "0")=="1",
                  MAX_CONTENT_LENGTH=2*1024*1024)
DB=os.environ.get("CARPAL_DB", str(Path(app.instance_path)/"carpal.sqlite3"))
Path(DB).parent.mkdir(parents=True,exist_ok=True)
SCHEMA="""
create table if not exists users(id integer primary key, handle text unique not null, name text not null, password text not null);
create table if not exists friends(a integer not null,b integer not null, requester integer not null, accepted integer default 0, primary key(a,b));
create table if not exists blocks(owner integer not null, target integer not null, primary key(owner,target));
create table if not exists vehicles(id integer primary key, owner integer not null, name text not null, detail text not null);
create table if not exists messages(id integer primary key, sender integer not null, recipient integer not null, body text not null default '', audio blob, mime text, created integer not null);
create table if not exists shares(owner integer not null, viewer integer not null, expires integer not null, lat real, lon real, updated integer, primary key(owner,viewer));
create table if not exists limits(key text primary key, n integer not null, expires integer not null);
"""
def db():
    if "db" not in g:
        g.db=sqlite3.connect(DB, timeout=10)
        g.db.row_factory=sqlite3.Row
        g.db.execute("pragma journal_mode=WAL")
    return g.db
with app.app_context():
    db().executescript(SCHEMA)
@app.teardown_appcontext
def close_db(_):
    conn=g.pop("db",None)
    if conn: conn.close()
def now(): return int(time.time())
def uid(): return session.get("uid")
def fail(msg,status=400): return jsonify(error=msg),status
def rows(sql,args=()): return [dict(x) for x in db().execute(sql,args)]
def write(sql,args=()):
    db().execute(sql,args); db().commit()
def payload(): return request.get_json(silent=True) or {}
def integer(v):
    try: return int(v)
    except (ValueError,TypeError,OverflowError): return -1
def pair(a,b): return tuple(sorted((a,b)))
def blocked(a,b):
    return db().execute("select 1 from blocks where (owner=? and target=?) or (owner=? and target=?)",(a,b,b,a)).fetchone() is not None
def connected(a,b):
    if a==b or blocked(a,b): return False
    return db().execute("select 1 from friends where a=? and b=? and accepted=1",pair(a,b)).fetchone() is not None
def auth(fn):
    @wraps(fn)
    def inner(*a,**kw):
        if not uid(): return fail("Sign in first.",401)
        return fn(*a,**kw)
    return inner
@app.before_request
def protect():
    if request.path.startswith("/api/") and request.method!="GET":
        t=session.get("csrf","")
        if not t or not secrets.compare_digest(t,request.headers.get("X-CSRF-Token","")): return fail("Refresh the page and try again.",403)
    if request.path.startswith("/api/") and uid():
        write("delete from shares where expires<=?",(now(),))
@app.after_request
def headers(resp):
    if request.path.startswith("/api/") or request.path=="/": resp.headers["Cache-Control"]="no-store"
    resp.headers["X-Content-Type-Options"]="nosniff"
    resp.headers["Referrer-Policy"]="no-referrer"
    resp.headers["X-Frame-Options"]="DENY"
    resp.headers["Permissions-Policy"]="geolocation=(self), microphone=(self), camera=()"
    resp.headers["Content-Security-Policy"]="default-src 'self'; script-src 'self' https://unpkg.com; style-src 'self' 'unsafe-inline' https://unpkg.com; img-src 'self' data: https://*.tile.openstreetmap.org https://unpkg.com; media-src 'self' blob:; connect-src 'self'; object-src 'none'; frame-ancestors 'none'; base-uri 'self'"
    return resp
@app.get("/")
def index():
    if "csrf" not in session: session["csrf"]=secrets.token_urlsafe(32)
    return render_template("index.html",csrf=session["csrf"])
@app.get("/api/me")
def me():
    u=rows("select id,handle,name from users where id=?",(uid(),))
    return jsonify(user=u[0] if u else None)
def throttle(key,limit,seconds):
    t=now()
    conn=db()
    conn.execute("delete from limits where expires<=?",(t,))
    conn.execute("insert into limits values(?,1,?) on conflict(key) do update set n=n+1",(key,t+seconds))
    n=conn.execute("select n from limits where key=?",(key,)).fetchone()[0]
    conn.commit()
    return n<=limit
@app.post("/api/auth")
def login():
    if not throttle("auth:"+str(request.remote_addr),20,900): return fail("Too many attempts. Try later.",429)
    p=payload(); h=str(p.get("handle","")).strip().lower(); pw=str(p.get("password",""))
    if not re.fullmatch(r"[a-z0-9_]{3,24}",h) or not 12<=len(pw)<=128: return fail("Use a 3–24 character username and a 12–128 character password.")
    if p.get("register"):
        name=str(p.get("name","")).strip()
        if not 1<=len(name)<=60: return fail("Enter a display name.")
        try: write("insert into users(handle,name,password) values(?,?,?)",(h,name,generate_password_hash(pw)))
        except sqlite3.IntegrityError: return fail("Username unavailable.",409)
    u=db().execute("select * from users where handle=?",(h,)).fetchone()
    if not u or not check_password_hash(u["password"],pw): return fail("Invalid username or password.",401)
    session.clear();session["uid"]=u["id"];session["csrf"]=secrets.token_urlsafe(32)
    return jsonify(ok=True,csrf=session["csrf"])
@app.post("/api/logout")
@auth
def logout():
    write("delete from shares where owner=?",(uid(),))
    session.clear()
    return jsonify(ok=True)
@app.get("/api/find")
@auth
def find():
    h=request.args.get("handle","").strip().lower()
    if not throttle("find:"+str(uid()),60,900): return fail("Search limit reached.",429)
    found=rows("select id,handle,name from users where handle=? and id<>?",(h,uid()))
    return jsonify(users=[u for u in found if not blocked(uid(),u["id"])])
@app.get("/api/friends")
@auth
def friends():
    out=[]
    for f in rows("select * from friends where a=? or b=?",(uid(),uid())):
        other=f["b"] if f["a"]==uid() else f["a"]
        if blocked(uid(),other): continue
        u=rows("select id,handle,name from users where id=?",(other,))[0]
        out.append({**u,"accepted":bool(f["accepted"]),"incoming":f["requester"]!=uid()})
    return jsonify(friends=out)
@app.post("/api/friend")
@auth
def friend():
    p=payload(); b=integer(p.get("id")); a=uid(); action=p.get("action")
    if b==a or not db().execute("select 1 from users where id=?",(b,)).fetchone(): return fail("Unknown user.")
    x,y=pair(a,b)
    if action=="request":
        if blocked(a,b): return fail("Unavailable.",403)
        if not throttle("request:"+str(a),30,86400): return fail("Friend request limit reached.",429)
        write("insert or ignore into friends(a,b,requester) values(?,?,?)",(x,y,a))
    elif action=="accept":
        if blocked(a,b): return fail("Unavailable.",403)
        write("update friends set accepted=1 where a=? and b=? and requester=? and accepted=0",(x,y,b))
    elif action in ("remove","block"):
        if action=="block": db().execute("insert or ignore into blocks values(?,?)",(a,b))
        db().execute("delete from friends where a=? and b=?",(x,y))
        db().execute("delete from shares where (owner=? and viewer=?) or (owner=? and viewer=?)",(a,b,b,a))
        db().commit()
    else: return fail("Unknown action.")
    return jsonify(ok=True)
@app.get("/api/garage")
@auth
def garage():
    owner=integer(request.args.get("owner",uid()))
    if owner!=uid() and not connected(uid(),owner): return fail("Private garage.",403)
    return jsonify(vehicles=rows("select id,name,detail from vehicles where owner=?",(owner,)))
@app.post("/api/garage")
@auth
def garage_write():
    p=payload()
    if p.get("remove"):
        write("delete from vehicles where owner=? and id=?",(uid(),integer(p.get("remove"))))
    else:
        name=str(p.get("name","")).strip(); detail=str(p.get("detail","")).strip()
        if not 1<=len(name)<=80 or len(detail)>300: return fail("Check vehicle name and description.")
        if db().execute("select count(*) from vehicles where owner=?",(uid(),)).fetchone()[0]>=20: return fail("Garage limit reached.")
        write("insert into vehicles(owner,name,detail) values(?,?,?)",(uid(),name,detail))
    return jsonify(ok=True)
@app.get("/api/messages/<int:other>")
@auth
def messages(other):
    if not connected(uid(),other): return fail("Approved friends only.",403)
    return jsonify(messages=rows("select id,sender,body,created,(audio is not null) as voice from (select * from messages where (sender=? and recipient=?) or (sender=? and recipient=?) order by id desc limit 100) order by id",(uid(),other,other,uid())))
@app.post("/api/messages/<int:other>")
@auth
def send(other):
    if not connected(uid(),other): return fail("Approved friends only.",403)
    if not throttle("message:"+str(uid()),120,300): return fail("Message limit reached.",429)
    audio=request.files.get("audio")
    if audio:
        mime=audio.mimetype
        if mime not in ("audio/webm","audio/ogg","audio/mp4","audio/wav"): return fail("Unsupported audio format.")
        raw=audio.read(1024*1024+1)
        if not raw or len(raw)>1024*1024: return fail("Voice message exceeds 1 MB.")
        write("insert into messages(sender,recipient,audio,mime,created) values(?,?,?,?,?)",(uid(),other,raw,mime,now()))
    else:
        text=str(payload().get("text","")).strip()
        if not 1<=len(text)<=2000: return fail("Enter a message up to 2,000 characters.")
        write("insert into messages(sender,recipient,body,created) values(?,?,?,?)",(uid(),other,text,now()))
    return jsonify(ok=True)
@app.get("/api/audio/<int:message>")
@auth
def audio(message):
    m=db().execute("select * from messages where id=?",(message,)).fetchone()
    if not m or not m["audio"] or uid() not in (m["sender"],m["recipient"]) or not connected(m["sender"],m["recipient"]): abort(404)
    return Response(m["audio"],mimetype=m["mime"],headers={"Content-Disposition":"inline"})
@app.post("/api/share/start")
@auth
def start_share():
    p=payload(); other=integer(p.get("id")); minutes=integer(p.get("minutes"))
    if not connected(uid(),other) or minutes not in (15,30,60): return fail("Choose an approved friend and duration.")
    write("insert or replace into shares(owner,viewer,expires,lat,lon,updated) values(?,?,?,null,null,null)",(uid(),other,now()+60*minutes))
    return jsonify(ok=True)
@app.post("/api/share/update")
@auth
def update_share():
    p=payload(); other=integer(p.get("id"))
    try: lat=float(p["lat"]); lon=float(p["lon"])
    except (ValueError,TypeError,KeyError,OverflowError): return fail("Invalid location.")
    if not (math.isfinite(lat) and math.isfinite(lon) and -90<=lat<=90 and -180<=lon<=180): return fail("Invalid location.")
    if not connected(uid(),other): return fail("Sharing ended.",403)
    result=db().execute("update shares set lat=?,lon=?,updated=? where owner=? and viewer=? and expires>?",(round(lat,4),round(lon,4),now(),uid(),other,now()))
    db().commit()
    if result.rowcount!=1: return fail("Sharing expired.",403)
    return jsonify(ok=True)
@app.post("/api/share/stop")
@auth
def stop_share():
    write("delete from shares where owner=?",(uid(),))
    return jsonify(ok=True)
@app.get("/api/map")
@auth
def map_data():
    t=now()
    data=rows("select s.owner as id,u.name,s.lat,s.lon,s.updated,s.expires from shares s join users u on u.id=s.owner where s.viewer=? and s.expires>? and s.updated>? and s.lat is not null",(uid(),t,t-90))
    return jsonify(points=[x for x in data if connected(uid(),x["id"])], outgoing=rows("select viewer,expires from shares where owner=? and expires>?",(uid(),t)))
@app.get("/health")
def health(): return jsonify(ok=True)
if __name__=="__main__":
    app.run(host="127.0.0.1",port=8000,debug=False)
