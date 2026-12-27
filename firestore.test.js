const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_producer_1";
const BOB_UID = "bob_producer_2";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProjectPayload(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    title: "Midnight Jakarta",
    bpm: 120,
    timeSignatureNum: 4,
    timeSignatureDen: 4,
    musicalKey: "A Minor",
    loopEnabled: true,
    loopStartBeat: 0.0,
    loopEndBeat: 16.0,
    masterVolume: 0.9,
    masterEffects: [
      { effectType: "MASTERING_CHAIN", bypassed: false, wetDry: 0.85, params: { drive: 0.25 } },
    ],
    tracks: [
      {
        id: "trk_1",
        name: "Grand Piano",
        instrument: "GRAND_PIANO",
        volume: 0.8,
        pan: 0.0,
        muted: false,
        solo: false,
      },
    ],
    thumbnailPalette: "emerald_obsidian",
    createdAt: now,
    updatedAt: now,
  };
}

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

test("Unauthenticated user cannot list, read, or write projects or presets", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/projects`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/projects`).doc("proj_1").set(validProjectPayload(ALICE_UID))
  );
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/presets`).get());
});

test("Owner can create, list, update, and delete projects with Kotlin-aligned payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const projectRef = aliceDb.collection(`users/${ALICE_UID}/projects`).doc("proj_1");

  await assertSucceeds(projectRef.set(validProjectPayload(ALICE_UID)));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/projects`).get());

  // Partial update preserving createdAt and userId
  await assertSucceeds(
    projectRef.update({
      title: "Midnight Jakarta v2",
      bpm: 128,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    projectRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject shadow/ghost field injection
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/projects`).doc("proj_ghost").set({
      ...validProjectPayload(ALICE_UID),
      isAdmin: true,
    })
  );

  // Reject invalid BPM out of range
  await assertFails(
    projectRef.update({
      bpm: 999,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future tampered timestamp
  await assertFails(
    projectRef.update({
      bpm: 124,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Cross-user isolation blocks Bob from reading or modifying Alice projects and checkpoints", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection(`users/${ALICE_UID}/projects`).doc("proj_alice").set(validProjectPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/projects`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/projects`).doc("proj_alice").get());
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/projects`).doc("proj_alice").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Checkpoints require existing parent project and are immutable once created", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const projRef = aliceDb.collection(`users/${ALICE_UID}/projects`).doc("proj_cp");
  const cpRef = projRef.collection("checkpoints").doc("cp_1");

  // Fails before parent project exists
  await assertFails(
    cpRef.set({
      userId: ALICE_UID,
      projectId: "proj_cp",
      label: "Initial",
      source: "USER",
      bpm: 120,
      tracks: [],
      masterEffects: [],
      createdAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(projRef.set(validProjectPayload(ALICE_UID)));

  // Succeeds after parent project exists
  await assertSucceeds(
    cpRef.set({
      userId: ALICE_UID,
      projectId: "proj_cp",
      label: "Before AI: Viola Layer",
      source: "AI_PRODUCER",
      bpm: 120,
      tracks: [],
      masterEffects: [],
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Updates to checkpoints are always rejected
  await assertFails(cpRef.update({ label: "Tampered" }));
});

test("Effect presets enforce ownership, parameter bounds, and schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const presetRef = aliceDb.collection(`users/${ALICE_UID}/presets`).doc("preset_1");
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    presetRef.set({
      userId: ALICE_UID,
      name: "Warm Cathedral Hall",
      effectType: "REVERB",
      wetDry: 0.42,
      params: { roomSize: 0.85, damping: 0.35 },
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    presetRef.update({
      wetDry: 1.8,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/presets`).get());
});
