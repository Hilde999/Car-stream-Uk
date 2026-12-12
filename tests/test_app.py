import os,tempfile,unittest
tmp=tempfile.TemporaryDirectory()
os.environ["CARPAL_DB"]=tmp.name+"/test.sqlite3"
from app import app
class SocialTest(unittest.TestCase):
 def test_private_flow(self):
    a,b,c=[app.test_client() for _ in range(3)]
    def post(client,path,data):
        with client.session_transaction() as s: token=s["csrf"]
        return client.post("/api/"+path,json=data,headers={"X-CSRF-Token":token})
    ids=[]
    for client,name in zip((a,b,c),("alice","bobby","charlie")):
        client.get("/")
        self.assertEqual(post(client,"auth",{"handle":name,"name":name,"password":"long-test-password","register":True}).status_code,200)
        ids.append(client.get("/api/me").json["user"]["id"])
    x,y,z=ids
    self.assertEqual(a.get(f"/api/messages/{y}").status_code,403)
    self.assertEqual(post(a,"friend",{"id":y,"action":"request"}).status_code,200)
    self.assertEqual(post(a,"friend",{"id":y,"action":"accept"}).status_code,200)
    self.assertEqual(a.get(f"/api/messages/{y}").status_code,403)
    post(b,"friend",{"id":x,"action":"accept"})
    self.assertEqual(post(a,f"messages/{y}",{"text":"hello"}).status_code,200)
    self.assertEqual(b.get(f"/api/messages/{x}").json["messages"][0]["body"],"hello")
    self.assertEqual(c.get(f"/api/messages/{x}").status_code,403)
    self.assertEqual(post(a,"share/start",{"id":y,"minutes":15}).status_code,200)
    post(a,"share/update",{"id":y,"lat":51.5,"lon":-0.1})
    self.assertEqual(len(b.get("/api/map").json["points"]),1)
    self.assertEqual(c.get("/api/map").json["points"],[])
    post(b,"friend",{"id":x,"action":"block"})
    self.assertEqual(b.get("/api/map").json["points"],[])
    self.assertEqual(a.get(f"/api/messages/{y}").status_code,403)
    self.assertEqual(post(a,"share/update",{"id":y,"lat":51.6,"lon":0.0}).status_code,403)
    self.assertEqual(a.post("/api/garage",json={"name":"bad csrf"}).status_code,403)
if __name__=="__main__":unittest.main()
