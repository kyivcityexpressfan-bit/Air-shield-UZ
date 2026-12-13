const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uz_101";
const BOB_UID = "bob_uz_202";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

test("Unauthenticated user cannot read or write leaderboard or runs", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("leaderboard").where("visibility", "==", "PUBLIC").get()
  );
  await assertFails(
    unauthDb.collection("leaderboard").doc(ALICE_UID).set({
      userId: ALICE_UID,
      callsign: "Диспетчер-1",
      bestScore: 500,
      highestLevel: 2,
      trainsSaved: 4,
      threatsNeutralized: 3,
      visibility: "PUBLIC",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("runs").get()
  );
});

test("Authenticated owner can create and partially update their leaderboard entry", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("leaderboard").doc(ALICE_UID).set({
      userId: ALICE_UID,
      callsign: "Київ-Центр",
      bestScore: 1200,
      highestLevel: 3,
      trainsSaved: 9,
      threatsNeutralized: 7,
      visibility: "PUBLIC",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("leaderboard").doc(ALICE_UID).update({
      bestScore: 2450,
      highestLevel: 5,
      trainsSaved: 18,
      threatsNeutralized: 15,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection("leaderboard").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject @DocumentId 'id' field injection
  await assertFails(
    aliceDb.collection("leaderboard").doc(BOB_UID).set({
      id: BOB_UID,
      userId: BOB_UID,
      callsign: "Spoof",
      bestScore: 9999,
      highestLevel: 10,
      trainsSaved: 10,
      threatsNeutralized: 10,
      visibility: "PUBLIC",
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Leaderboard enforces public query alignment and prevents cross-user tampering", async () => {
  const now = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("leaderboard").doc(BOB_UID).set({
      userId: BOB_UID,
      callsign: "Львів-Радар",
      bestScore: 3100,
      highestLevel: 6,
      trainsSaved: 22,
      threatsNeutralized: 19,
      visibility: "PUBLIC",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("leaderboard").doc("private_user").set({
      userId: "private_user",
      callsign: "Прихований",
      bestScore: 5000,
      highestLevel: 9,
      trainsSaved: 30,
      threatsNeutralized: 28,
      visibility: "PRIVATE",
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Filtered PUBLIC query succeeds
  await assertSucceeds(
    aliceDb.collection("leaderboard").where("visibility", "==", "PUBLIC").get()
  );

  // Unfiltered list query fails
  await assertFails(aliceDb.collection("leaderboard").get());

  // Reading private entry of another user fails
  await assertFails(
    aliceDb.collection("leaderboard").doc("private_user").get()
  );

  // Updating Bob's entry fails
  await assertFails(
    aliceDb.collection("leaderboard").doc(BOB_UID).update({
      bestScore: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Future timestamp fails
  await assertFails(
    aliceDb.collection("leaderboard").doc(ALICE_UID).set({
      userId: ALICE_UID,
      callsign: "FutureCheat",
      bestScore: 100,
      highestLevel: 1,
      trainsSaved: 1,
      threatsNeutralized: 1,
      visibility: "PUBLIC",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("User shift runs subcollection enforces strict user ownership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("runs").doc("run_1").set({
      userId: ALICE_UID,
      score: 1850,
      levelReached: 4,
      trainsSaved: 12,
      threatsNeutralized: 10,
      hitsTaken: 1,
      durationSeconds: 145,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("runs").get()
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("runs").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("runs").doc("run_2").set({
      userId: BOB_UID,
      score: 100,
      levelReached: 1,
      trainsSaved: 1,
      threatsNeutralized: 1,
      hitsTaken: 0,
      durationSeconds: 30,
      createdAt: created,
      updatedAt: created,
    })
  );
});
