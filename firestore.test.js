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

function buildValidProjectPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    title: "Neon Orbit 3D",
    description: "Three.js arcade cube prototype",
    templateId: "neon_cube",
    htmlCode: "<div id=\"hud\">Score: 0</div>",
    cssCode: "body { margin: 0; overflow: hidden; }",
    jsCode: "const scene = new THREE.Scene();",
    assetNames: ["sky.png", "jump.mp3"],
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated user: cannot read, list, create, or delete projects", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("projects").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("proj_1")
      .set(buildValidProjectPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("proj_1")
      .delete()
  );
});

test("Authenticated owner: valid create, list, get, partial update, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("projects");

  await assertSucceeds(col.doc("proj_1").set(buildValidProjectPayload(ALICE_UID)));

  // Empty optional description omitted (matches Kotlin .filterValues { it != null })
  const noDesc = buildValidProjectPayload(ALICE_UID);
  delete noDesc.description;
  await assertSucceeds(col.doc("proj_2").set(noDesc));

  // Query aligned with ProjectRepository.observeProjects
  await assertSucceeds(col.orderBy("updatedAt", "desc").get());
  await assertSucceeds(col.doc("proj_1").get());

  // Partial update preserving createdAt and userId
  await assertSucceeds(
    col.doc("proj_1").update({
      title: "Neon Orbit 3D v2",
      jsCode: "const scene = new THREE.Scene(); console.log('v2');",
      assetNames: ["sky.png", "jump.mp3", "laser.wav"],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(col.doc("proj_2").delete());
});

test("Cross-user isolation: Bob cannot read, list, create, update, or delete Alice's projects", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("alice_proj")
      .set(buildValidProjectPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceCol = bobDb.collection("users").doc(ALICE_UID).collection("projects");

  await assertFails(aliceCol.get());
  await assertFails(aliceCol.doc("alice_proj").get());
  await assertFails(
    aliceCol.doc("bob_inject").set(buildValidProjectPayload(BOB_UID))
  );
  await assertFails(
    aliceCol.doc("alice_proj").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(aliceCol.doc("alice_proj").delete());
});

test("Validation & immutability guards: reject @DocumentId key, ghost fields, future timestamps, oversized strings, and createdAt/userId mutation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("projects");

  // Reject @DocumentId 'id' inside payload
  await assertFails(
    col.doc("bad_id_field").set(
      buildValidProjectPayload(ALICE_UID, {
        id: "bad_id_field",
      })
    )
  );

  // Reject ghost field (shadow update test)
  await assertFails(
    col.doc("ghost_proj").set(
      buildValidProjectPayload(ALICE_UID, {
        isAdmin: true,
      })
    )
  );

  // Reject invalid document ID poisoning
  await assertFails(
    col.doc("bad$doc@id!").set(buildValidProjectPayload(ALICE_UID))
  );

  // Reject future timestamp
  await assertFails(
    col.doc("future_ts").set(
      buildValidProjectPayload(ALICE_UID, {
        createdAt: new Date(Date.now() + 120000),
      })
    )
  );

  // Reject blank or oversized title
  await assertFails(
    col.doc("empty_title").set(buildValidProjectPayload(ALICE_UID, { title: "" }))
  );
  await assertFails(
    col
      .doc("long_title")
      .set(buildValidProjectPayload(ALICE_UID, { title: "A".repeat(81) }))
  );

  // Reject immutable field mutation on update
  await assertSucceeds(col.doc("proj_immut").set(buildValidProjectPayload(ALICE_UID)));
  await assertFails(
    col.doc("proj_immut").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    col.doc("proj_immut").update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
