// Disposable Auth Emulator only. Never point these tests at production.
const {test} = require("node:test");
const assert = require("node:assert/strict");
const project = process.env.GCP_PROJECT || "demo-fridgechef-rules";
const host = process.env.FIREBASE_AUTH_EMULATOR_HOST;
if (!host || !/^(127\.0\.0\.1|localhost):\d+$/.test(host) || !project.startsWith("demo-")) {
  throw new Error("Auth tests require a local emulator and a demo project.");
}
const base = `http://${host}`;
async function auth(action, data) {
  const response = await fetch(`${base}/identitytoolkit.googleapis.com/v1/accounts:${action}?key=emulator-key`, {
    method: "POST", headers: {"Content-Type":"application/json"}, body: JSON.stringify(data)
  });
  return {status: response.status, body: await response.json()};
}
async function codeFor(email, type) {
  const response = await fetch(`${base}/emulator/v1/projects/${project}/oobCodes`);
  const json = await response.json();
  const code = json.oobCodes?.filter(code => code.email === email && code.requestType === type).at(-1);
  assert.ok(code, `Missing emulator ${type} email`);
  return code.oobCode;
}
test("Email registration, verification, login and password reset work without changing uid", async () => {
  const email = `account-${Date.now()}@example.test`;
  const password = "Test-password-123";
  const created = await auth("signUp", {email, password, returnSecureToken:true});
  assert.equal(created.status, 200);
  const uid = created.body.localId;
  const profile = await auth("update", {idToken: created.body.idToken, displayName: "Đầu bếp thử nghiệm"});
  assert.equal(profile.status, 200);
  assert.equal((await auth("signUp", {email, password, returnSecureToken:true})).status, 400);
  assert.equal((await auth("sendOobCode", {requestType:"VERIFY_EMAIL", idToken:created.body.idToken})).status, 200);
  assert.equal((await auth("update", {oobCode: await codeFor(email, "VERIFY_EMAIL")})).status, 200);
  const login = await auth("signInWithPassword", {email, password, returnSecureToken:true});
  assert.equal(login.status, 200);
  assert.equal(login.body.localId, uid);
  const lookup = await auth("lookup", {idToken:login.body.idToken});
  assert.equal(lookup.body.users[0].emailVerified, true);
  assert.equal(lookup.body.users[0].displayName, "Đầu bếp thử nghiệm");
  assert.equal((await auth("signInWithPassword", {email, password:"incorrect", returnSecureToken:true})).status, 400);
  assert.equal((await auth("sendOobCode", {requestType:"PASSWORD_RESET", email})).status, 200);
  assert.equal((await auth("resetPassword", {oobCode: await codeFor(email,"PASSWORD_RESET"), newPassword:"Changed-password-456"})).status, 200);
  assert.equal((await auth("signInWithPassword", {email, password, returnSecureToken:true})).status, 400);
  const changed = await auth("signInWithPassword", {email, password:"Changed-password-456", returnSecureToken:true});
  assert.equal(changed.status, 200);
  assert.equal(changed.body.localId, uid);
});
test("Linking password to an authenticated Google account preserves identity", async () => {
  const email = `google-${Date.now()}@example.test`;
  const googleToken = [Buffer.from(JSON.stringify({alg:"none"})).toString("base64url"),
    Buffer.from(JSON.stringify({sub:`google-${Date.now()}`,email,email_verified:true,name:"Google thử nghiệm",aud:"emulator"})).toString("base64url"),""].join(".");
  const google = await auth("signInWithIdp", {requestUri:"http://localhost", postBody:`id_token=${encodeURIComponent(googleToken)}&providerId=google.com`, returnSecureToken:true});
  assert.equal(google.status, 200);
  const linked = await auth("update", {idToken:google.body.idToken, email, password:"Linked-password-123", returnSecureToken:true});
  assert.equal(linked.status, 200);
  const login = await auth("signInWithPassword", {email, password:"Linked-password-123", returnSecureToken:true});
  assert.equal(login.status, 200);
  assert.equal(login.body.localId, google.body.localId);
});
