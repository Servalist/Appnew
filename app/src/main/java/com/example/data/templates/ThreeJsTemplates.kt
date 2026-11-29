package com.example.data.templates

data class ThreeJsTemplate(
    val id: String,
    val name: String,
    val badge: String,
    val description: String,
    val htmlCode: String,
    val cssCode: String,
    val jsCode: String
)

object ThreeJsTemplates {
    val all: List<ThreeJsTemplate> = listOf(
        ThreeJsTemplate(
            id = "neon_cube",
            name = "Neon Orbit Dodge",
            badge = "ARCADE",
            description = "Touch-steered 3D neon runner with glowing orbs, WebAudio SFX, and asset hooks.",
            htmlCode = """
<div id="hud">
  <div class="pill">SCORE <span id="score">0</span></div>
  <div class="pill accent" id="status">DRAG TO STEER</div>
</div>
<div id="game-over" class="hidden">
  <h1>CORE OVERLOAD</h1>
  <p>Final Score: <span id="final-score">0</span></p>
  <button id="restart-btn">PLAY AGAIN</button>
</div>
            """.trimIndent(),
            cssCode = """
* { box-sizing: border-box; user-select: none; -webkit-user-select: none; }
html, body {
  margin: 0;
  padding: 0;
  width: 100%;
  height: 100%;
  overflow: hidden;
  background: radial-gradient(circle at 50% 30%, #162244 0%, #060913 100%);
  font-family: system-ui, -apple-system, sans-serif;
  touch-action: none;
}
canvas { display: block; width: 100%; height: 100%; }
#hud {
  position: fixed;
  top: 14px;
  left: 14px;
  right: 14px;
  display: flex;
  justify-content: space-between;
  pointer-events: none;
  z-index: 10;
}
.pill {
  padding: 8px 14px;
  border-radius: 999px;
  background: rgba(11, 16, 32, 0.78);
  border: 1px solid rgba(34, 211, 238, 0.45);
  color: #e2e8f0;
  font-weight: 700;
  font-size: 13px;
  letter-spacing: 0.06em;
  backdrop-filter: blur(8px);
}
.pill.accent {
  border-color: rgba(245, 158, 11, 0.55);
  color: #fde68a;
}
#game-over {
  position: fixed;
  inset: 0;
  background: rgba(6, 9, 19, 0.84);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: #f8fafc;
  z-index: 20;
  gap: 12px;
}
#game-over.hidden { display: none; }
#game-over h1 { margin: 0; color: #22d3ee; letter-spacing: 0.08em; }
#restart-btn {
  margin-top: 8px;
  padding: 12px 26px;
  border: none;
  border-radius: 12px;
  background: linear-gradient(135deg, #22d3ee, #06b6d4);
  color: #04212b;
  font-weight: 800;
  font-size: 15px;
  cursor: pointer;
}
            """.trimIndent(),
            jsCode = """
const scene = new THREE.Scene();
scene.fog = new THREE.FogExp2(0x060913, 0.045);

const camera = new THREE.PerspectiveCamera(65, window.innerWidth / window.innerHeight, 0.1, 100);
camera.position.set(0, 3.2, 6.8);
camera.lookAt(0, 0.6, -4);

const renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true });
renderer.setSize(window.innerWidth, window.innerHeight);
renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
document.body.appendChild(renderer.domElement);

const ambient = new THREE.AmbientLight(0x94a3b8, 0.9);
scene.add(ambient);
const keyLight = new THREE.PointLight(0x22d3ee, 2.2, 30);
keyLight.position.set(0, 5, 4);
scene.add(keyLight);

const grid = new THREE.GridHelper(60, 40, 0x22d3ee, 0x1e2947);
grid.position.y = -0.6;
scene.add(grid);

// Optional custom texture from Assets drawer (drag & drop image into JS!)
const playerMat = new THREE.MeshStandardMaterial({
  color: 0x22d3ee,
  emissive: 0x0e7490,
  metalness: 0.4,
  roughness: 0.25
});
const firstImageKey = Object.keys(window.THREEFORGE_ASSETS || {}).find(k => /\.(png|jpe?g|webp)$/i.test(k));
if (firstImageKey) {
  playerMat.map = new THREE.TextureLoader().load(THREEFORGE_ASSETS[firstImageKey]);
  playerMat.color.setHex(0xffffff);
  playerMat.needsUpdate = true;
}

const player = new THREE.Mesh(new THREE.BoxGeometry(0.95, 0.95, 0.95), playerMat);
player.position.y = 0.1;
scene.add(player);

const obstacles = [];
const orbs = [];
let targetX = 0;
let score = 0;
let alive = true;
let speed = 0.24;

function playBeep(freq, dur) {
  try {
    const ctx = new (window.AudioContext || window.webkitAudioContext)();
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.frequency.value = freq;
    gain.gain.exponentialRampToValueAtTime(0.001, ctx.currentTime + dur);
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start();
    osc.stop(ctx.currentTime + dur);
  } catch (_) {}
}

function spawnEntity() {
  const isOrb = Math.random() < 0.42;
  const laneX = (Math.random() - 0.5) * 7.2;
  if (isOrb) {
    const orb = new THREE.Mesh(
      new THREE.OctahedronGeometry(0.42, 0),
      new THREE.MeshStandardMaterial({ color: 0xf59e0b, emissive: 0xb45309 })
    );
    orb.position.set(laneX, 0.35, -36);
    scene.add(orb);
    orbs.push(orb);
  } else {
    const obs = new THREE.Mesh(
      new THREE.BoxGeometry(1.1, 1.3, 1.1),
      new THREE.MeshStandardMaterial({ color: 0xef4444, emissive: 0x7f1d1d })
    );
    obs.position.set(laneX, 0.15, -36);
    scene.add(obs);
    obstacles.push(obs);
  }
}

const scoreEl = document.getElementById('score');
const finalScoreEl = document.getElementById('final-score');
const gameOverEl = document.getElementById('game-over');
document.getElementById('restart-btn').addEventListener('click', () => {
  obstacles.forEach(o => scene.remove(o));
  orbs.forEach(o => scene.remove(o));
  obstacles.length = 0;
  orbs.length = 0;
  score = 0;
  speed = 0.24;
  targetX = 0;
  player.position.x = 0;
  alive = true;
  scoreEl.textContent = '0';
  gameOverEl.classList.add('hidden');
});

function handlePointer(clientX) {
  const norm = (clientX / window.innerWidth) * 2 - 1;
  targetX = Math.max(-3.6, Math.min(3.6, norm * 4.2));
}
window.addEventListener('pointermove', e => handlePointer(e.clientX));
window.addEventListener('pointerdown', e => handlePointer(e.clientX));

window.addEventListener('resize', () => {
  camera.aspect = window.innerWidth / window.innerHeight;
  camera.updateProjectionMatrix();
  renderer.setSize(window.innerWidth, window.innerHeight);
});

let frame = 0;
function animate() {
  requestAnimationFrame(animate);
  frame++;
  grid.position.z = (grid.position.z + speed) % 1.5;

  if (alive) {
    player.position.x += (targetX - player.position.x) * 0.16;
    player.rotation.y += 0.03;
    player.rotation.z = (player.position.x - targetX) * 0.22;

    if (frame % 26 === 0) spawnEntity();
    speed = Math.min(0.55, speed + 0.00012);

    for (let i = orbs.length - 1; i >= 0; i--) {
      const o = orbs[i];
      o.position.z += speed;
      o.rotation.y += 0.07;
      if (o.position.distanceTo(player.position) < 1.0) {
        score += 25;
        scoreEl.textContent = score;
        playBeep(680, 0.12);
        scene.remove(o);
        orbs.splice(i, 1);
      } else if (o.position.z > 8) {
        scene.remove(o);
        orbs.splice(i, 1);
      }
    }

    for (let i = obstacles.length - 1; i >= 0; i--) {
      const b = obstacles[i];
      b.position.z += speed;
      if (Math.abs(b.position.x - player.position.x) < 0.85 && Math.abs(b.position.z - player.position.z) < 0.85) {
        alive = false;
        playBeep(150, 0.35);
        finalScoreEl.textContent = score;
        gameOverEl.classList.remove('hidden');
      } else if (b.position.z > 8) {
        score += 5;
        scoreEl.textContent = score;
        scene.remove(b);
        obstacles.splice(i, 1);
      }
    }
  }
  renderer.render(scene, camera);
}
animate();
            """.trimIndent()
        ),
        ThreeJsTemplate(
            id = "terrain_runner",
            name = "Voxel Horizon",
            badge = "WORLD",
            description = "Procedural 3D wireframe mountain flyover with touch camera orbit.",
            htmlCode = """
<div class="hud">VOXEL HORIZON • TOUCH &amp; DRAG TO TILT</div>
            """.trimIndent(),
            cssCode = """
html, body { margin: 0; width: 100%; height: 100%; overflow: hidden; background: #070b18; touch-action: none; }
.hud {
  position: fixed; top: 14px; left: 14px; padding: 8px 14px; border-radius: 999px;
  background: rgba(11, 16, 32, 0.78); border: 1px solid rgba(167, 139, 250, 0.5);
  color: #ddd6fe; font: 700 12px/1 system-ui; letter-spacing: 0.08em; z-index: 10;
}
            """.trimIndent(),
            jsCode = """
const scene = new THREE.Scene();
scene.fog = new THREE.FogExp2(0x070b18, 0.035);
const camera = new THREE.PerspectiveCamera(60, window.innerWidth / window.innerHeight, 0.1, 120);
camera.position.set(0, 6, 14);

const renderer = new THREE.WebGLRenderer({ antialias: true });
renderer.setSize(window.innerWidth, window.innerHeight);
renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
document.body.appendChild(renderer.domElement);

const geo = new THREE.PlaneGeometry(48, 48, 36, 36);
geo.rotateX(-Math.PI / 2);
const mat = new THREE.MeshBasicMaterial({ color: 0x22d3ee, wireframe: true });
const terrain = new THREE.Mesh(geo, mat);
scene.add(terrain);

const sun = new THREE.Mesh(
  new THREE.IcosahedronGeometry(2.6, 1),
  new THREE.MeshBasicMaterial({ color: 0xf59e0b, wireframe: true })
);
sun.position.set(0, 7, -20);
scene.add(sun);

let tiltX = 0;
let tiltY = 0;
window.addEventListener('pointermove', e => {
  tiltX = ((e.clientX / window.innerWidth) - 0.5) * 4;
  tiltY = ((e.clientY / window.innerHeight) - 0.5) * 2;
});
window.addEventListener('resize', () => {
  camera.aspect = window.innerWidth / window.innerHeight;
  camera.updateProjectionMatrix();
  renderer.setSize(window.innerWidth, window.innerHeight);
});

let t = 0;
const pos = geo.attributes.position;
function animate() {
  requestAnimationFrame(animate);
  t += 0.04;
  for (let i = 0; i < pos.count; i++) {
    const x = pos.getX(i);
    const z = pos.getZ(i);
    const wave = Math.sin(x * 0.25 + t) * 1.4 + Math.cos(z * 0.22 - t * 1.3) * 1.4;
    pos.setY(i, wave);
  }
  pos.needsUpdate = true;
  sun.rotation.y += 0.01;
  camera.position.x += (tiltX - camera.position.x) * 0.08;
  camera.position.y += (6 - tiltY - camera.position.y) * 0.08;
  camera.lookAt(0, 1.5, -10);
  renderer.render(scene, camera);
}
animate();
            """.trimIndent()
        ),
        ThreeJsTemplate(
            id = "audio_pulse",
            name = "Sonic Core 3D",
            badge = "AUDIO",
            description = "Interactive 3D crystal core that pulses on tap or with your imported audio assets.",
            htmlCode = """
<button id="pulse-btn">TAP OR PLAY AUDIO</button>
            """.trimIndent(),
            cssCode = """
html, body { margin: 0; width: 100%; height: 100%; overflow: hidden; background: #090d1a; }
#pulse-btn {
  position: fixed; bottom: 24px; left: 50%; transform: translateX(-50%);
  padding: 12px 22px; border-radius: 999px; border: 1px solid #22d3ee;
  background: rgba(14, 74, 92, 0.85); color: #a5f3fc; font: 700 13px system-ui;
  letter-spacing: 0.08em; cursor: pointer; z-index: 10;
}
            """.trimIndent(),
            jsCode = """
const scene = new THREE.Scene();
const camera = new THREE.PerspectiveCamera(60, window.innerWidth / window.innerHeight, 0.1, 100);
camera.position.z = 5.5;

const renderer = new THREE.WebGLRenderer({ antialias: true });
renderer.setSize(window.innerWidth, window.innerHeight);
renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
document.body.appendChild(renderer.domElement);

scene.add(new THREE.AmbientLight(0xffffff, 0.6));
const light = new THREE.PointLight(0xf59e0b, 2.5, 25);
light.position.set(3, 3, 4);
scene.add(light);

const core = new THREE.Mesh(
  new THREE.IcosahedronGeometry(1.5, 1),
  new THREE.MeshStandardMaterial({ color: 0x22d3ee, wireframe: true })
);
scene.add(core);

let pulse = 0;
let activeAudio = null;
document.getElementById('pulse-btn').addEventListener('click', () => {
  pulse = 0.55;
  const audioKey = Object.keys(window.THREEFORGE_ASSETS || {}).find(k => /\.(mp3|wav|ogg|m4a)$/i.test(k));
  if (audioKey) {
    if (activeAudio) activeAudio.pause();
    activeAudio = new Audio(THREEFORGE_ASSETS[audioKey]);
    activeAudio.play().catch(e => console.warn(e));
  }
});

window.addEventListener('resize', () => {
  camera.aspect = window.innerWidth / window.innerHeight;
  camera.updateProjectionMatrix();
  renderer.setSize(window.innerWidth, window.innerHeight);
});

function animate() {
  requestAnimationFrame(animate);
  pulse *= 0.92;
  const s = 1 + pulse;
  core.scale.set(s, s, s);
  core.rotation.x += 0.012 + pulse * 0.04;
  core.rotation.y += 0.018;
  renderer.render(scene, camera);
}
animate();
            """.trimIndent()
        ),
        ThreeJsTemplate(
            id = "blank",
            name = "Blank Three.js Canvas",
            badge = "STARTER",
            description = "Clean Three.js boilerplate ready for custom HTML, CSS, JS, and assets.",
            htmlCode = "<div id=\"info\">ThreeForge Ready</div>",
            cssCode = """
html, body { margin: 0; width: 100%; height: 100%; overflow: hidden; background: #0b1020; }
#info {
  position: fixed; top: 12px; left: 12px; color: #22d3ee;
  font: 600 12px monospace; letter-spacing: 0.05em;
}
            """.trimIndent(),
            jsCode = """
const scene = new THREE.Scene();
const camera = new THREE.PerspectiveCamera(60, window.innerWidth / window.innerHeight, 0.1, 100);
camera.position.z = 4;

const renderer = new THREE.WebGLRenderer({ antialias: true });
renderer.setSize(window.innerWidth, window.innerHeight);
renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
document.body.appendChild(renderer.domElement);

const cube = new THREE.Mesh(
  new THREE.BoxGeometry(1.3, 1.3, 1.3),
  new THREE.MeshNormalMaterial()
);
scene.add(cube);

window.addEventListener('resize', () => {
  camera.aspect = window.innerWidth / window.innerHeight;
  camera.updateProjectionMatrix();
  renderer.setSize(window.innerWidth, window.innerHeight);
});

function animate() {
  requestAnimationFrame(animate);
  cube.rotation.x += 0.012;
  cube.rotation.y += 0.018;
  renderer.render(scene, camera);
}
animate();
            """.trimIndent()
        )
    )

    fun byId(id: String): ThreeJsTemplate = all.firstOrNull { it.id == id } ?: all.first()
}
