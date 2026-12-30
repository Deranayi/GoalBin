const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_pitchiq_1";
const BOB_UID = "bob_pitchiq_2";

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

function validSlip(uid) {
  const ts = new Date(Date.now() - 5000);
  return {
    userId: uid,
    title: "Safe Double",
    category: "SAFE",
    stake: 25.0,
    combinedOdds: 2.15,
    estimatedProbability: 56.4,
    potentialReturn: 53.75,
    status: "PENDING",
    selections: [
      {
        matchId: "m1",
        homeTeam: "Arsenal",
        awayTeam: "Chelsea",
        market: "Double Chance",
        pick: "1X",
        odds: 1.45,
        probability: 75.0,
        status: "PENDING",
      },
    ],
    createdAt: ts,
    updatedAt: ts,
  };
}

function validPrediction(uid) {
  const ts = new Date(Date.now() - 5000);
  return {
    userId: uid,
    matchId: "tsdb_1001",
    homeTeam: "Liverpool",
    awayTeam: "Everton",
    league: "Premier League",
    kickoffDate: "2026-12-30",
    market: "Both Teams To Score",
    pick: "Yes",
    probability: 61.5,
    confidence: 74.0,
    riskLevel: "MEDIUM",
    fairOdds: 1.63,
    justification: "Strong attacking form in last 10 matches.",
    outcome: "PENDING",
    createdAt: ts,
    updatedAt: ts,
  };
}

test("Unauthenticated user cannot read or write bet_slips or predictions", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("bet_slips").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("bet_slips")
      .doc("slip_1")
      .set(validSlip(ALICE_UID))
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("predictions")
      .doc("pred_1")
      .set(validPrediction(ALICE_UID))
  );
});

test("Owner can create, list, edit, settle, and lock bet_slip", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("bet_slips")
    .doc("slip_1");

  await assertSucceeds(ref.set(validSlip(ALICE_UID)));
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bet_slips").get()
  );

  // Edit pending slip
  await assertSucceeds(
    ref.update({
      stake: 50.0,
      potentialReturn: 107.5,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Settle slip
  await assertSucceeds(
    ref.update({
      status: "WON",
      actualProfitLoss: 57.5,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Terminal state lock: modifying after WON fails
  await assertFails(
    ref.update({
      status: "LOST",
      actualProfitLoss: -50.0,
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Cross-user access to bet_slips and predictions is denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("bet_slips")
      .doc("bob_slip")
      .set(validSlip(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("bet_slips")
      .doc("bob_slip")
      .get()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("bet_slips").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("bet_slips")
      .doc("bob_slip")
      .delete()
  );
});

test("Predictions enforce immutability after settlement and reject ghost fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("predictions")
    .doc("pred_1");

  await assertSucceeds(ref.set(validPrediction(ALICE_UID)));

  // Reject ghost field on create
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("predictions")
      .doc("pred_ghost")
      .set({ ...validPrediction(ALICE_UID), isAdmin: true })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("predictions")
      .doc("pred_future")
      .set({
        ...validPrediction(ALICE_UID),
        createdAt: new Date(Date.now() + 60000),
      })
  );

  // Update bookmaker odds before kickoff succeeds
  await assertSucceeds(
    ref.update({
      bookmakerOdds: 1.85,
      expectedValue: 0.1378,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Settle prediction
  await assertSucceeds(
    ref.update({
      outcome: "WON",
      actualResult: "2-1 FT",
      brierScore: 0.1482,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject modification once settled
  await assertFails(
    ref.update({
      outcome: "LOST",
      brierScore: 0.3782,
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Owner can manage synced settings", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 2000);
  const ref = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("settings")
    .doc("prefs");

  await assertSucceeds(
    ref.set({
      userId: ALICE_UID,
      preferredCurrency: "$",
      defaultStake: 20.0,
      preferredLeague: "Premier League",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    ref.update({
      defaultStake: 35.0,
      preferredLeague: "Champions League",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
