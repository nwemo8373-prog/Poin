const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const ADMIN_UID = "admin_999";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("caller_directory").get());
  await assertFails(unauthDb.collection("spam_reports").get());
  await assertFails(unauthDb.collection("chats").get());
});

test("User profile and blocked_numbers isolation (owner succeeds, cross-user fails)", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      languageCode: "en",
      darkMode: true,
      aiSummaryConsent: true,
      contactSyncConsent: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("blocked_numbers").doc("num_1").set({
      userId: ALICE_UID,
      phoneNumber: "+201001112222",
      normalizedNumber: "+201001112222",
      listType: "BLACKLIST",
      reason: "Telemarketer",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("blocked_numbers").get()
  );
});

test("Caller directory anti-spoofing: regular users cannot write; admin can curate", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admins").doc(ADMIN_UID).set({ role: "admin" });
  });

  await assertFails(
    aliceDb.collection("caller_directory").doc("+201099998888").set({
      normalizedNumber: "+201099998888",
      verifiedName: "Spoofed Bank",
      category: "BUSINESS",
      trustScore: 100,
      spamReportCount: 0,
      verified: true,
      sourceLabel: "Self",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("caller_directory").doc("+201099998888").set({
      normalizedNumber: "+201099998888",
      verifiedName: "Verified Support",
      category: "BUSINESS",
      trustScore: 95,
      spamReportCount: 0,
      verified: true,
      sourceLabel: "Verified Registry",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("caller_directory").doc("+201099998888").get());
});

test("Spam reports enforce reporterUid ownership and query filters", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("spam_reports").doc("rep_1").set({
      reporterUid: ALICE_UID,
      phoneNumber: "+201122334455",
      normalizedNumber: "+201122334455",
      category: "SCAM",
      notes: "Phishing call",
      confidenceWeight: 5,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("spam_reports").where("reporterUid", "==", ALICE_UID).get()
  );

  // Unfiltered query must fail
  await assertFails(aliceDb.collection("spam_reports").get());
  await assertFails(bobDb.collection("spam_reports").doc("rep_1").get());
});

test("Encrypted chat & messages enforce memberUids membership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_1").set({
      title: "Secure Thread",
      groupChat: false,
      ownerUid: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      pinnedBy: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_1").collection("messages").doc("msg_1").set({
      senderUid: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      messageType: "TEXT",
      ciphertext: "aGVsbG8=",
      iv: "MTIzNDU2Nzg5MDEy",
      readBy: [ALICE_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("chats").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("chats").doc("chat_1").collection("messages").where("memberUids", "array-contains", BOB_UID).get()
  );

  // Shadow update with ghost field fails
  await assertFails(
    aliceDb.collection("chats").doc("chat_2").set({
      id: "chat_2",
      title: "Shadow",
      groupChat: false,
      ownerUid: ALICE_UID,
      memberUids: [ALICE_UID],
      pinnedBy: [],
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("VoIP signaling sessions enforce participantUids and terminal ENDED lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("voip_calls").doc("call_1").set({
      callerUid: ALICE_UID,
      calleeUid: BOB_UID,
      participantUids: [ALICE_UID, BOB_UID],
      callType: "VIDEO",
      status: "RINGING",
      sdpOffer: "v=0...",
      voiceEffect: "NONE",
      videoQuality: "720P",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("voip_calls").doc("call_1").update({
      status: "ENDED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Terminal ENDED state cannot be mutated
  await assertFails(
    aliceDb.collection("voip_calls").doc("call_1").update({
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});
