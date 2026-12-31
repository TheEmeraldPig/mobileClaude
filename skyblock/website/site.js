{
// The first address of the website.
if (location.hostname.endsWith("github.io")) location.replace("https://solo-skyblock.onrender.com/" + location.pathname.split("/").pop() + location.hash);
const $ = id => document.getElementById(id), all = q => document.querySelectorAll(q);
const fill = (id, list, f) => { if ($(id)) $(id).innerHTML = list.map(f).join(""); };
const item = ([icon, title, text, more]) => `<div class="item"><img class="px" src="img/${icon}.png" alt=""><h3>${title}</h3><p>${text}</p>${more ? `<p>${more}</p>` : ""}</div>`;

// ---- What every page has ----
all("[data-name]").forEach(e => e.textContent = SITE.name);
if (/^https:\/\//.test(SITE.discord)) all("[data-discord]").forEach(e => { e.href = SITE.discord; e.hidden = false; });
if (SITE.address) all("[data-address]").forEach(e => e.textContent = SITE.address);
all("[data-copy]").forEach(b => {
  if (SITE.address) b.textContent = "Copy " + SITE.address;
  b.onclick = async () => {
    if (!SITE.address) return void ($("said").textContent = "The server isn't open yet. Its address will be here when it is.");
    try { await navigator.clipboard.writeText(SITE.address); $("said").textContent = "Copied. In Minecraft, go to Multiplayer, Add Server, and paste it."; }
    catch { $("said").textContent = "Type this in Minecraft: " + SITE.address; }
  };
});

// ---- Home and guide ----
fill("more", [["robots", "Build robots", "Four kinds that farm, mine, chop wood and hunt for you."], ["spawner", "Stack spawners", "Put the same ones together and turn a corner of your island into a farm."],
  ["quests", "Follow the quests", "69 of them in six trees, with money and crates along the way."], ["crate_legendary", "Open crates", "You find them while you play. We don't sell them for real money."],
  ["relic_staff", "Collect relics", "A staff that calls lightning, a dagger that lets you dash, a whistle for shadow wolves."], ["pshop", "Trade with others", "Open offers in the player shops, or swap things face to face."]], item);
fill("jobs", [["job_miner", "Mining", "$100 for every 64 cobblestone. Ores count four times."], ["job_farmer", "Farming", "$120 for every 32 ripe crops."], ["job_lumberjack", "Chopping wood", "$80 for every 32 logs."],
  ["job_slayer", "Fighting", "$60 for every 20 mobs."], ["job_fisher", "Fishing", "$200 for every 5 catches."]], item);
fill("dungeon-list", [["theme_crypt", "Forgotten Crypt", "From level 1. The Bone Tyrant throws bones and calls up helpers.", "Full armor set: you heal when you hit."],
  ["theme_frost", "Frozen Keep", "From level 8. Everything here slows you down, and the Frost Warden makes it rain ice.", "Full armor set: your hits slow enemies."],
  ["theme_overgrown", "Overgrown Hive", "From level 15. Poison everywhere, and the Rot Mother isn't alone for long.", "Full armor set: attackers hurt themselves."],
  ["theme_inferno", "Ember Forge", "From level 25. The Ember Lord charges at you, so keep moving.", "Full armor set: your hits set enemies on fire."],
  ["theme_void", "Void Citadel", "From level 40. The Void Monarch pulls you in and vanishes.", "Full armor set: you sometimes dodge a hit."]], item);
fill("gates", [["E", 1, "1,500", "200", "Common"], ["D", 10, "4,000", "600", "Common"], ["C", 20, "10,000", "1,500", "Rare"], ["B", 35, "25,000", "4,000", "Rare"], ["A", 50, "60,000", "10,000", "Epic"], ["S", 75, "150,000", "25,000", "Legendary"]],
  ([r, l, m, x, c]) => `<tr><th>${r}</th><td>${l}</td><td>$${m}</td><td>${x}</td><td>${c}</td></tr>`);
fill("robots", [["robot_farmer", "Farmer", "Harvests and replants. Put it in the middle of your field."], ["robot_miner", "Miner", "Works your cobblestone generator."],
  ["robot_lumberjack", "Lumberjack", "Fells trees and plants new ones."], ["robot_hunter", "Hunter", "Takes care of what your spawners make."]], item);
fill("commands", [["/menu", "Opens the menu with everything in it"], ["/is", "Takes you to your island"], ["/hub", "Takes you to the hub"], ["/shop", "Opens the shop"], ["/sellall", "Sells everything in your inventory that the shop takes"], ["/dungeon", "Opens the dungeon gates"],
  ["/quests", "Shows the quest trees"], ["/stats", "Your level, and points to spend on it"], ["/daily", "Your daily reward"], ["/is invite Name", "Asks a friend to live on your island"], ["/is visit", "A list of islands to visit"], ["/is lock", "Keeps visitors out, or lets them in again"],
  ["/trade Name", "Swaps items and money safely"], ["/pay Name 100", "Sends somebody money"], ["/playershop", "What other players are selling"], ["/profile", "Your profiles"]], ([c, t]) => `<tr><td class="n"><code>${c}</code></td><td>${t}</td></tr>`);

// ---- Store ----
fill("islands", ISLANDS, ([id, name, gems, about, chest]) => item(["type_" + id, name + " Island", about + " In the chest: " + chest + ".", `<b>${gems} gems</b>`]));
if ($("compare")) $("compare").innerHTML = `<thead><tr><th></th><th>No rank</th>${RANKS.map(r => `<th>${r.name}</th>`).join("")}</tr></thead><tbody>` + [
  ["More from jobs, dungeons and daily rewards", "", r => r.pay], ["Dungeons open again sooner", "", r => r.wait], ["Fly on your island and in the hub", "", r => r.fly && "Yes"], ["Profiles", 2, r => r.profiles], ["Price in gems", "", r => r.gems.toLocaleString("en-US")]]
  .map(([t, none, f]) => `<tr><th>${t}</th><td>${none || "&ndash;"}</td>${RANKS.map(r => `<td>${f(r) || "&ndash;"}</td>`).join("")}</tr>`).join("") + "</tbody>";

const goods = [...GEMS.map(g => ({ ...g, icon: "gems" })), ...RANKS.map(r => ({ ...r, rank: true, about: `${r.pay} more pay${r.wait ? `, ${r.wait} less waiting` : ""}${r.fly ? ", flying" : ""} and ${r.profiles} profiles.` }))];
const api = "https://headless.tebex.io/api", token = encodeURIComponent(SITE.tebexToken.trim());
// "off": no store yet. "busy": asking Tebex. "open", or "down" when Tebex doesn't answer.
let state = token ? "busy" : "off", currency = SITE.currency, basket = [];
const money = n => new Intl.NumberFormat("en-US", { style: "currency", currency }).format(n);
const known = n => goods.find(g => g.name === n);
const sold = g => state !== "open" || g.id;
try { basket = JSON.parse(localStorage.getItem("basket") || "[]").filter(known); $("player").value = localStorage.getItem("player") || ""; } catch {}

const card = rank => (g, i) => g.rank === rank && sold(g) ? `<article class="card"><img class="px" src="img/${g.icon}.png" alt=""><h3>${g.name}</h3><p>${g.about}</p><div class="price">${money(g.price)}</div><button class="btn" data-add="${i}">Add to basket</button></article>` : "";
const draw = () => {
  try { localStorage.setItem("basket", JSON.stringify(basket)); } catch {}
  fill("gems", goods, card(undefined));
  fill("ranks", goods, card(true));
  const items = basket.map(known).filter(sold);
  $("bag").textContent = items.length ? `Basket (${items.length})` : "Basket";
  $("lines").innerHTML = items.map(g => `<div class="line"><img class="px" src="img/${g.icon}.png" alt=""><b>${g.name}</b><span>${money(g.price)}</span><button type="button" class="x" data-drop="${g.name}" aria-label="Take out ${g.name}">&times;</button></div>`).join("") || `<p>There's nothing in here yet. <a href="store.html">Have a look at the store</a>.</p>`;
  $("total").textContent = money(items.reduce((s, g) => s + g.price, 0));
  $("pay").disabled = state !== "open" || !items.length;
  $("pay").textContent = { off: "The store isn't open yet", busy: "One moment...", down: "The store can't be reached" }[state] || "Go to checkout";
  $("how").textContent = state === "off" ? "" : "You pay on the secure page of Tebex, our payment company. Tax may be added there.";
  if (!$("note") || $("note").dataset.done) return;
  $("note").hidden = state === "open" || state === "busy";
  $("note").textContent = state === "off" ? "The store isn't open yet. You can look around, but prices may still change." : "We can't reach the store right now. Please try again in a few minutes.";
};

const ask = async (path, body) => {
  const r = await fetch(api + path, { headers: { Accept: "application/json", ...(body && { "Content-Type": "application/json" }) }, ...(body && { method: "POST", body: JSON.stringify(body) }) });
  const j = await r.json().catch(() => ({}));
  if (!r.ok || !j.data) throw new Error(j.detail || j.error_message || j.message || j.title || "");
  return j.data;
};
const load = async () => {
  try {
    const packages = (await ask(`/accounts/${token}/categories?includePackages=1`)).flatMap(c => c.packages || []);
    const plain = s => s.toLowerCase().replace(/[^a-z0-9]/g, "");
    for (const g of goods) {
      const p = packages.find(p => plain(p.name) === plain(g.name));
      if (p) { g.id = p.id; g.price = p.total_price; currency = p.currency || currency; }
    }
    state = "open";
  } catch { state = "down"; }
  draw();
};
$("form").onsubmit = async e => {
  e.preventDefault();
  const username = $("player").value.trim(), items = basket.map(known).filter(g => g.id);
  $("oops").textContent = "";
  if (!/^\w{2,16}$/.test(username)) { $("oops").textContent = "Please type your Minecraft name exactly as it is in the game."; return $("player").focus(); }
  if (state !== "open" || !items.length) return;
  try { localStorage.setItem("player", username); } catch {}
  $("pay").disabled = true; $("pay").textContent = "One moment...";
  try {
    const back = location.origin + location.pathname.replace(/[^/]*$/, "store.html");
    let b = await ask(`/accounts/${token}/baskets`, { username, complete_url: back + "#thanks", cancel_url: back, complete_auto_redirect: true });
    const count = new Map();
    for (const g of items) count.set(g.id, (count.get(g.id) || 0) + 1);
    const ident = b.ident;
    for (const [package_id, quantity] of count) b = await ask(`/baskets/${ident}/packages`, { package_id, quantity });
    if (!/^https:\/\//.test(b.links?.checkout)) throw new Error("");
    location.href = b.links.checkout;
  } catch (x) {
    draw();
    $("oops").textContent = "That didn't work, and you haven't paid anything. " + (x instanceof TypeError || !x.message ? "Please try again in a moment." : x.message);
  }
};
document.addEventListener("click", e => {
  const add = e.target.closest("[data-add]"), drop = e.target.closest("[data-drop]");
  if (add) {
    const g = goods[add.dataset.add];
    // One rank is enough: a better one has everything the others have.
    if (g.rank) basket = basket.filter(n => !known(n).rank);
    basket.push(g.name);
    draw();
    $("basket").showModal();
  }
  if (drop) { basket.splice(basket.indexOf(drop.dataset.drop), 1); draw(); }
});
$("bag").onclick = () => $("basket").showModal();
$("shut").onclick = () => $("basket").close();
$("basket").onclick = e => { if (e.target === $("basket")) $("basket").close(); };
// Coming back from the checkout with the browser's Back button shows the page as it was left.
addEventListener("pageshow", e => { if (e.persisted) draw(); });
if (location.hash === "#thanks" && $("note")) {
  basket = [];
  $("note").dataset.done = 1;
  $("note").hidden = false;
  $("note").textContent = "Thank you! Tebex has sent you an email. What you bought should be in the game in a few minutes.";
}
draw();
if (token) load();
}
