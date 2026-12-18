package game

// Glowdelve's run layer. A delve is a run of short, seeded levels in three acts. Each level
// is a slice of the destructible, lit world: dig, fight and gather your way east to the
// portal. Every third level ends with a boss that seals the portal until it falls. Between
// levels the path splits (campfire, trader, cache or shrine), defeating creatures gives
// experience, and each level-up offers a choice of boons. Dying ends the delve. What carries
// over between delves is progress.json: records and the classes they unlock.

import (
	"encoding/json"
	"fmt"
	"math"
	"math/rand"
	"os"
	"strconv"
	"time"
)

const (
	themeGreen = iota
	themeDunes
	themeDeep
)

var (
	lvW     int // width of the level in cells, from world x = 0 (0 = an endless world, as behind the menu)
	lvTheme int
)

const (
	levelsPerAct = 3
	lastLevel    = 9
	// the deep levels are a band of caves between these rows
	deepTop = 760
	deepBot = 940
)

type actInfo struct {
	name, about string
	theme       int
	boss        string
}

var acts = []actInfo{
	{"Greenwood", "Sunlit hills over shallow caves. Copper and coal near the surface.", themeGreen, "Mossback"},
	{"Sunscour Dunes", "Sand that slides when you dig under it. Iron runs shallow here.", themeDunes, "The Dune Warden"},
	{"Gloam Depths", "No sky at all. Crystal light, lava below, and gold in the rock.", themeDeep, "The Gloam Warden"},
}

func levelAct(l int) int     { return min(len(acts)-1, max(0, (l-1)/levelsPerAct)) }
func isBossLevel(l int) bool { return l%levelsPerAct == 0 }
func levelName(l int) string {
	return fmt.Sprintf("%s %d-%d", acts[levelAct(l)].name, levelAct(l)+1, (l-1)%levelsPerAct+1)
}

// ---- State ----

type RunState struct {
	Active   bool           `json:"active"`
	Seed     string         `json:"seed"`
	Level    int            `json:"level"`
	Class    string         `json:"class"`
	XP       int            `json:"xp"`
	Lvl      int            `json:"lvl"`
	Boons    map[string]int `json:"boons"`
	Kills    int            `json:"kills"`
	Mined    int            `json:"mined"`
	Bosses   int            `json:"bosses"`
	PortalWX int            `json:"portalWX"`
	PortalY  int            `json:"portalY"` // the row the portal stands on
	Pending  int            `json:"pending"` // level-ups whose boon hasn't been picked yet
	Started  int64          `json:"started"`
	Next     bool           `json:"-"` // go on to the next level as soon as play resumes
	Offer    []string       `json:"-"` // boons or paths on screen
	shrine   bool
}

var run RunState

// Progress kept between delves
type Progress struct {
	Runs   int             `json:"runs"`
	Wins   int             `json:"wins"`
	Best   int             `json:"best"` // deepest level reached
	Kills  int             `json:"kills"`
	Mined  int             `json:"mined"`
	Bosses int             `json:"bosses"`
	Seen   map[string]bool `json:"seen"` // classes already announced as unlocked
}

var prog = Progress{Seen: map[string]bool{}}

func loadProgress() {
	if b, err := os.ReadFile(dataPath("progress.json")); err == nil {
		json.Unmarshal(b, &prog)
	}
	if prog.Seen == nil {
		prog.Seen = map[string]bool{}
	}
}

func saveProgress() {
	b, _ := json.MarshalIndent(prog, "", "  ")
	writeFileAtomic(dataPath("progress.json"), b)
}

func boon(id string) int {
	if !run.Active || lvW == 0 {
		return 0
	}
	return run.Boons[id]
}

// ---- Classes ----

type kitItem struct {
	id string
	n  int
}

type classInfo struct {
	id, name, perk, unlock string
	body, light            [3]int
	kit                    []kitItem
	boons                  map[string]int
	open                   func() bool
}

var classes = []classInfo{
	{id: "delver", name: "Delver", perk: "No perk, no weakness.", unlock: "",
		body: [3]int{124, 98, 255}, light: [3]int{196, 180, 255},
		kit:  []kitItem{{"woodpick", 1}, {"woodsword", 1}, {"torch", 8}, {"berries", 3}},
		open: func() bool { return true }},
	{id: "miner", name: "Miner", perk: "Digs 50% faster. Starts with a stone pickaxe and bombs.", unlock: "Mine 1500 blocks",
		body: [3]int{236, 170, 72}, light: [3]int{255, 220, 150},
		kit:   []kitItem{{"pickaxe", 1}, {"bomb", 3}, {"torch", 12}, {"berries", 2}},
		boons: map[string]int{"dig": 2},
		open:  func() bool { return prog.Mined >= 1500 }},
	{id: "knight", name: "Knight", perk: "One extra heart. Starts with a copper sword and armor.", unlock: "Defeat a boss",
		body: [3]int{150, 156, 172}, light: [3]int{206, 212, 226},
		kit:   []kitItem{{"woodpick", 1}, {"coppersword", 1}, {"copperarmor", 1}, {"berries", 2}},
		boons: map[string]int{"tough": 1},
		open:  func() bool { return prog.Bosses >= 1 }},
	{id: "hunter", name: "Hunter", perk: "Hits 1 harder and earns 50% more coins.", unlock: "Defeat 100 creatures",
		body: [3]int{240, 86, 112}, light: [3]int{255, 170, 180},
		kit:   []kitItem{{"woodpick", 1}, {"woodsword", 1}, {"bomb", 2}, {"torch", 6}},
		boons: map[string]int{"sharp": 1, "greed": 1},
		open:  func() bool { return prog.Kills >= 100 }},
	{id: "wisp", name: "Wisp", perk: "Levitates 60% longer and glows. Starts with potions.", unlock: "Reach the Gloam Depths",
		body: [3]int{90, 200, 240}, light: [3]int{190, 245, 255},
		kit:   []kitItem{{"woodpick", 1}, {"woodsword", 1}, {"potion", 2}, {"gem", 2}},
		boons: map[string]int{"float": 2, "glow": 1},
		open:  func() bool { return prog.Best >= 7 }},
	{id: "starborn", name: "Starborn", perk: "Extra heart, +1 damage, and a copper pickaxe and lantern.", unlock: "Win a delve",
		body: [3]int{246, 204, 70}, light: [3]int{255, 240, 180},
		kit:   []kitItem{{"copperpick", 1}, {"coppersword", 1}, {"lantern", 1}, {"potion", 1}},
		boons: map[string]int{"tough": 1, "sharp": 1},
		open:  func() bool { return prog.Wins >= 1 }},
}

func classByID(id string) *classInfo {
	for i := range classes {
		if classes[i].id == id {
			return &classes[i]
		}
	}
	return &classes[0]
}

// The mote is drawn in its class's colours
func classTint() ([3]int, [3]int, bool) {
	if !run.Active || lvW == 0 {
		return [3]int{}, [3]int{}, false
	}
	c := classByID(run.Class)
	return c.body, c.light, c.id != "delver"
}

// ---- Boons ----

type boonInfo struct{ id, name, desc, icon string }

var boons = []boonInfo{
	{"tough", "Tough", "One more heart, and heal it", "heart"},
	{"sharp", "Sharp", "+1 damage to everything you hit", "coppersword"},
	{"dig", "Quick hands", "Mine 25% faster", "copperpick"},
	{"float", "Light feet", "Levitate 30% longer", "gem"},
	{"swift", "Swift", "Move 10% faster", "berries"},
	{"mend", "Mending", "Heal on your own twice as fast", "potion"},
	{"greed", "Greedy", "Creatures drop 50% more coins", "coin"},
	{"skin", "Thick skin", "Block 1 more damage from every hit", "copperarmor"},
	{"glow", "Glow", "Shine brighter in the dark", "torch"},
}

func boonByID(id string) boonInfo {
	for _, b := range boons {
		if b.id == id {
			return b
		}
	}
	return boons[0]
}

func applyBoon(id string) {
	run.Boons[id]++
	if id == "tough" {
		player.maxHP += 2
		player.hp = min(player.maxHP, player.hp+2)
	}
}

func pickBoons(n int) []string {
	ids := rand.Perm(len(boons))
	var out []string
	for _, i := range ids {
		if boons[i].id == "glow" && run.Boons["glow"] >= 2 {
			continue
		}
		out = append(out, boons[i].id)
		if len(out) == n {
			break
		}
	}
	return out
}

// ---- Hooks used by the rest of the game ----

func dmgBonus() int           { return boon("sharp") }
func mineMult() float64       { return 1 + 0.25*float64(boon("dig")) }
func levMult() float64        { return 1 + 0.3*float64(boon("float")) }
func speedMult() float64      { return 1 + 0.1*float64(boon("swift")) }
func regenFrames() int        { return 60 * 8 / (1 + boon("mend")) }
func armorBonus() int         { return boon("skin") }
func lightBonus() int         { return 8 * boon("glow") }
func coinMult() float64       { return 1 + 0.5*float64(boon("greed")) }
func xpNeed(lvl int) int      { return 10 + 7*lvl }
func inDelve() bool           { return run.Active && lvW > 0 }
func playerWX() float64       { return player.x/CELL + float64(baseChunk*CW) }
func portalLX() int           { return run.PortalWX - baseChunk*CW }
func runSeedFor(l int) string { return run.Seed + "-" + strconv.Itoa(l) }

func gainXP(n int) {
	if !inDelve() {
		return
	}
	run.XP += n
	for run.XP >= xpNeed(run.Lvl) {
		run.XP -= xpNeed(run.Lvl)
		run.Lvl++
		run.Pending++
		sfx("gem")
		burst(30, (player.x+player.w/2)/CELL, (player.y+player.h/2)/CELL, tipRGB, 2, 2, 40)
	}
}

// Called when a creature dies
func runKill(e *Entity) {
	if !inDelve() {
		return
	}
	run.Kills++
	prog.Kills++
	xp := kinds[e.kind].hp
	if e.boss {
		xp = 40
		bossDown = true
		run.Bosses++
		prog.Bosses++
		saveProgress()
		toast(e.name + " falls! The portal is open")
		shake = 14
	}
	gainXP(xp)
}

func runMined(n int) {
	if inDelve() {
		run.Mined += n
		prog.Mined += n
	}
}

// ---- Starting a delve and its levels ----

func startDelve(class string) {
	if netRole != netOff {
		leaveMultiplayer()
	}
	run = RunState{Active: true, Seed: randomSeed(), Class: class, Boons: map[string]int{}, Started: time.Now().Unix()}
	c := classByID(class)
	player.maxHP = 10
	for k, n := range c.boons {
		for i := 0; i < n; i++ {
			applyBoon(k)
		}
	}
	for i := range inv {
		inv[i] = nil
	}
	for _, k := range c.kit {
		addItem(k.id, k.n)
	}
	selected = 0
	player.hp = player.maxHP
	prog.Runs++
	saveProgress()
	world = WorldInfo{ID: "delve", Name: "Delve", Seed: run.Seed, Mode: modeNormal}
	startLevel(1)
}

func startLevel(n int) {
	run.Level = n
	prog.Best = max(prog.Best, n)
	a := acts[levelAct(n)]
	lvTheme = a.theme
	lvW = CW * 6
	if isBossLevel(n) {
		lvW = CW * 3
	}
	seedText = runSeedFor(n)
	seedN = seedFrom(seedText)
	saved = map[int][]uint16{}
	savedWalls, savedPaint, savedWPaint = map[int][]uint16{}, map[int][]uint16{}, map[int][]uint16{}
	objs, parts, ents = objs[:0], parts[:0], ents[:0]
	clear(dirty)
	baseChunk = lvW/CW/2 - NCH/2
	for i := 0; i < NCH; i++ {
		loadSlot(i)
	}
	bossDown = !isBossLevel(n)
	worldTime = 0.3 + rand.Float64()*0.1
	if lvTheme == themeDunes {
		worldTime = 0.42
	}
	// the start, and the portal at the far end
	sx := 32 - baseChunk*CW
	sy := prepSite(sx, 7)
	pl := lvW - 22 - baseChunk*CW
	run.PortalWX, run.PortalY = pl+baseChunk*CW, prepSite(pl, 9)
	player.vx, player.vy, player.energy, player.squash, player.invuln = 0, 0, 1, 0, 120
	player.x = float64(sx*CELL) - player.w/2
	player.y = float64(sy*CELL) - player.h - CELL
	unstick()
	updatePlayerCells()
	spawnWX, spawnY = sx+baseChunk*CW, 0
	populateLevel()
	started = true
	play()
	saveGame()
	msg := levelName(n) + "  -  reach the portal to the east"
	if isBossLevel(n) {
		msg = levelName(n) + "  -  " + a.boss + " guards the portal"
	}
	toast(msg)
	setMusicFor()
}

// Clear a pocket of air at local column lx with solid ground under it, and return the
// row of that ground (the feet stand just above it).
func prepSite(lx, half int) int {
	var floor int
	if lvTheme == themeDeep {
		wx := lx + baseChunk*CW
		floor = int(tunnelY(wx)) + 2
		for floor < deepBot && !isSolid(grid[floor*W+lx]) {
			floor++
		}
	} else {
		floor = groundTop(lx)
		for isLiquid(grid[floor*W+lx]) && floor < H-1 {
			floor++ // build the platform under the water
		}
		if t := grid[floor*W+lx]; !isSolid(t) {
			floor = groundTop(lx)
		}
	}
	for x := lx - half - 1; x <= lx+half+1; x++ {
		if x < 0 || x >= W {
			continue
		}
		for y := floor - 22; y < floor; y++ {
			if y >= 0 && grid[y*W+x] != BEDROCK {
				grid[y*W+x] = EMPTY
				wall[y*W+x] = 0
			}
		}
		for y := floor; y < floor+3 && y < H; y++ {
			if !isSolid(grid[y*W+x]) || grid[y*W+x] == SAND {
				grid[y*W+x] = STONE
			}
		}
		markDirty(x)
	}
	return floor
}

// Where the guaranteed tunnel through a deep level runs
func tunnelY(x int) float64 {
	return float64(deepTop+88) + noise1(float64(x), 70, 501)*45 + noise1(float64(x), 23, 502)*10
}

// Run levels reshape every chunk after the usual passes (rule 3 still holds: only the
// seed and world coordinates decide what comes out).
func shapeLevel(buf []uint8, cx, x0 int) {
	inside := x0+CW > 0 && x0 < lvW
	for lx := 0; lx < CW; lx++ {
		x := x0 + lx
		if lvTheme == themeDeep {
			if !inside {
				for y := 0; y < H; y++ {
					buf[y*CW+lx] = BEDROCK
				}
				continue
			}
			ty := tunnelY(x)
			r := 6 + (noise1(float64(x), 31, 503)+1)*3
			for y := 0; y < H; y++ {
				i := y*CW + lx
				switch {
				case y < deepTop-16 || y > deepBot+6:
					buf[i] = BEDROCK
				case y < deepTop:
					buf[i] = STONE
				case math.Abs(float64(y)-ty) < r && buf[i] != CHEST:
					buf[i] = EMPTY
				case y > deepBot-16 && buf[i] == EMPTY:
					buf[i] = LAVA
				}
			}
			continue
		}
		floor := surfaceAt(x) + 150 + int(noise1(float64(x), 30, 504)*8)
		for y := max(0, floor); y < H; y++ {
			buf[y*CW+lx] = BEDROCK
		}
	}
}

// How deep the ore tables think a spot is, so each act has its own metals near the surface
func oreDepth(d int) int {
	switch levelAct(run.Level) {
	case 0:
		return d * 13 / 10
	case 1:
		return d*5/2 + 120
	}
	return d
}

// ---- Creatures ----

type bossInfo struct {
	kind  entKind
	scale int
	hp    int
	dmg   int
}

var bossKinds = []bossInfo{
	{entBrute, 2, 70, 2},
	{entWarden, 2, 110, 2},
	{entWarden, 2, 170, 3},
}

// Creatures that live in each act
var actFoes = [][]struct {
	k entKind
	w float64
}{
	{{entGloom, 40}, {entSkitter, 35}, {entBat, 25}},
	{{entSkitter, 35}, {entShade, 30}, {entBat, 20}, {entBrute, 15}},
	{{entWisp, 30}, {entBat, 25}, {entGloom, 20}, {entBrute, 25}},
}

func pickFoe() entKind {
	t := actFoes[levelAct(run.Level)]
	sum := 0.0
	for _, p := range t {
		sum += p.w
	}
	r := rand.Float64() * sum
	for _, p := range t {
		if r -= p.w; r < 0 {
			return p.k
		}
	}
	return t[0].k
}

// Tougher creatures further in
func scaleFoe(e *Entity) {
	a := levelAct(run.Level)
	e.hp = int(math.Ceil(float64(e.hp) * (1 + 0.6*float64(a) + 0.1*float64((run.Level-1)%levelsPerAct))))
	e.dmgBonus = (a + 1) / 2
}

// Put a creature somewhere around local column lx; returns whether one was placed
func placeFoe(lx int) bool {
	if lx < 6 || lx >= W-6 {
		return false
	}
	k := pickFoe()
	ki := kinds[k]
	var y int
	switch {
	case lvTheme == themeDeep:
		y = int(tunnelY(lx+baseChunk*CW)) - ki.h/2 + rand.Intn(9) - 4
		if !ki.fly {
			y = int(tunnelY(lx+baseChunk*CW)) - 4
		}
	case ki.fly || rand.Float64() < 0.4:
		top := groundTop(lx)
		y = top - 10 - rand.Intn(30)
		if !ki.fly {
			y = top + 20 + rand.Intn(100) // underground, in a cave if there is one
		}
	default:
		y = groundTop(lx) - ki.h - 1
		if isLiquid(grid[groundTop(lx)*W+lx]) {
			return false
		}
	}
	if y < 4 || y+ki.h >= H-4 || !boxFree(lx, y, ki.w, ki.h) {
		return false
	}
	e := newFoe(k, lx, y)
	scaleFoe(e)
	if !ki.fly {
		for i := 0; i < 120 && !entHits(e, e.x, e.y+CELL); i++ {
			e.y += CELL
		}
	}
	ents = append(ents, e)
	return true
}

// Creatures already waiting along the level when it starts
func populateLevel() {
	n := 5 + run.Level
	if isBossLevel(run.Level) {
		n = 3
	}
	for i, tries := 0, 0; i < n && tries < 400; tries++ {
		wx := 70 + rand.Intn(max(1, lvW-110))
		if placeFoe(wx - baseChunk*CW) {
			i++
		}
	}
}

// Replaces Mote's spawning while delving
func runSpawn() {
	pcx := (player.x + player.w/2) / CELL
	if isBossLevel(run.Level) && !bossDown && frame%20 == 0 && playerWX() > float64(lvW)*0.3 {
		awake := false
		for _, e := range ents {
			awake = awake || e.boss
		}
		if !awake {
			spawnBoss()
			return
		}
	}
	if frame%150 != 0 {
		return
	}
	n := 0
	for _, e := range ents {
		if e.kind != entItem && !e.boss {
			n++
		}
	}
	if n >= 3+levelAct(run.Level)+run.Level/2 {
		return
	}
	for try := 0; try < 10; try++ {
		d := 70 + rand.Float64()*60
		if rand.Intn(2) == 0 {
			d = -d
		}
		lx := int(pcx + d)
		wx := lx + baseChunk*CW
		if wx < 4 || wx > lvW-4 {
			continue
		}
		if placeFoe(lx) {
			return
		}
	}
}

func spawnBoss() {
	b := bossKinds[levelAct(run.Level)]
	ki := kinds[b.kind]
	lx := int((player.x+player.w/2)/CELL) + 70
	if lx+baseChunk*CW > lvW-30 {
		lx = lvW - 30 - baseChunk*CW
	}
	y := groundTop(lx) - ki.h*b.scale - 30
	if lvTheme == themeDeep {
		y = int(tunnelY(lx+baseChunk*CW)) - ki.h*b.scale/2
	}
	e := newFoe(b.kind, lx, y)
	e.scale = b.scale
	e.w, e.h = e.w*float64(b.scale), e.h*float64(b.scale)
	e.hp, e.maxHP, e.dmgBonus, e.boss = b.hp, b.hp, b.dmg, true
	e.name = acts[levelAct(run.Level)].boss
	// make room for it
	cx, cy := lx+ki.w*b.scale/2, y+ki.h*b.scale/2
	for yy := cy - ki.h*b.scale; yy <= cy+ki.h*b.scale; yy++ {
		for xx := cx - ki.w*b.scale; xx <= cx+ki.w*b.scale; xx++ {
			if xx >= 0 && xx < W && yy >= 0 && yy < H && grid[yy*W+xx] != BEDROCK {
				dx, dy := float64(xx-cx)/float64(ki.w*b.scale), float64(yy-cy)/float64(ki.h*b.scale)
				if dx*dx+dy*dy < 0.5 {
					grid[yy*W+xx] = EMPTY
					markDirty(xx)
				}
			}
		}
	}
	ents = append(ents, e)
	toast(e.name + " awakens!")
	sfx("boom")
	shake = 10
}

// The boss in the loaded window, if any
func currentBoss() *Entity {
	for _, e := range ents {
		if e.boss {
			return e
		}
	}
	return nil
}

// ---- The portal ----

func portalOpen() bool { return bossDown }

// Keep the mote inside the level, and step through the portal
func runUpdate() {
	if !inDelve() || cur != scPlaying || run.Next {
		return
	}
	minX, maxX := float64((2-baseChunk*CW)*CELL), float64((lvW-2-baseChunk*CW)*CELL)-player.w
	if player.x < minX {
		player.x, player.vx = minX, 0
	}
	if player.x > maxX {
		player.x, player.vx = maxX, 0
	}
	player.hp = min(player.hp, player.maxHP)
	if run.Pending > 0 {
		openBoonScreen(false)
		return
	}
	px, py := portalLX(), run.PortalY
	cx, cy := (player.x+player.w/2)/CELL, (player.y+player.h/2)/CELL
	if math.Abs(cx-float64(px)) < 6 && cy > float64(py-20) && cy < float64(py) {
		if !portalOpen() {
			if frame%90 == 0 {
				toast("The portal is sealed. Defeat " + acts[levelAct(run.Level)].boss + " first")
			}
			return
		}
		enterPortal()
	}
}

func enterPortal() {
	sfx("gem")
	burst(50, float64(portalLX()), float64(run.PortalY-10), [3]int{201, 167, 255}, 3, 3, 50)
	if run.Level >= lastLevel {
		endDelve(true)
		return
	}
	openRoad()
}

// Drawn in the world: a ring of light standing on the ground
func drawPortal(put func(x, y int, c [3]int, s int), blend func(x, y int, c [3]int, a float64), ox, oy int) {
	if !inDelve() {
		return
	}
	cx, base := portalLX()-ox, run.PortalY-oy
	open := portalOpen()
	t := float64(frame) * 0.06
	for y := -19; y <= 0; y++ {
		for x := -7; x <= 7; x++ {
			dx, dy := float64(x)/6.5, (float64(y)+9.5)/9.5
			d := math.Sqrt(dx*dx + dy*dy)
			if d > 1.05 {
				continue
			}
			ang := math.Atan2(dy, dx)
			switch {
			case d > 0.82: // the rim
				c := [3]int{124, 98, 255}
				if math.Sin(ang*3+t*2) > 0.3 {
					c = [3]int{255, 222, 120}
				}
				if !open {
					c = [3]int{110, 104, 130}
					if math.Sin(ang*2+t) > 0.6 {
						c = [3]int{240, 86, 112}
					}
				}
				put(cx+x, base+y, c, 0)
			case open: // a swirl inside
				s := math.Sin(ang*2 + d*9 - t*3)
				c := mix([3]int{90, 67, 214}, [3]int{196, 180, 255}, (s+1)/2)
				blend(cx+x, base+y, c, 0.75)
			default:
				blend(cx+x, base+y, [3]int{40, 34, 70}, 0.5)
			}
		}
	}
}

func portalLight(seed func(lx, ly, lvl int, src uint8)) {
	if !inDelve() {
		return
	}
	if portalOpen() {
		seed(portalLX(), run.PortalY-10, 50, srcWarden)
	} else {
		seed(portalLX(), run.PortalY-10, 26, srcLava)
	}
}

// ---- The path between levels ----

type pathInfo struct{ id, name, desc, icon string }

var paths = []pathInfo{
	{"camp", "Campfire", "Rest: heal every heart", "torch"},
	{"trader", "Trader", "Spend your coins", "coin"},
	{"cache", "Cache", "A bundle of supplies", "bomb"},
	{"shrine", "Shrine", "Choose a boon", "gem"},
}

func pathByID(id string) pathInfo {
	for _, p := range paths {
		if p.id == id {
			return p
		}
	}
	return paths[0]
}

func openRoad() {
	ids := rand.Perm(len(paths))[:3]
	run.Offer = nil
	for _, i := range ids {
		run.Offer = append(run.Offer, paths[i].id)
	}
	saveGame()
	openScreen(scRoad)
}

func takePath(id string) {
	run.Next = true
	switch id {
	case "camp":
		player.hp = player.maxHP
		toast("You rest by the fire. Fully healed")
		play()
	case "trader":
		stockShop()
		openShop(rand.Intn(2))
	case "cache":
		got := cacheLoot()
		toast("The cache holds " + got)
		play()
	case "shrine":
		openBoonScreen(true)
	}
}

// The traders' stock suits the act
func stockShop() {
	a := levelAct(run.Level + 1)
	traderKinds[0].stock = []offer{{"torch", 10, 4}, {"berries", 5, 6}, {"potion", 1, 14}, {"bomb", 3, 12}, {"gem", 1, 25},
		{"heart", 1, 70 + 20*a}, {"lantern", 1, 45}}
	traderKinds[1].stock = []offer{{"copperbar", 3, 10}, {"ironbar", 3, 18}, {"copperpick", 1, 35}, {"coppersword", 1, 30},
		{"copperarmor", 1, 50}, {"ironpick", 1, 90}, {"ironsword", 1, 80}, {"ironarmor", 1, 120}}
	if a >= 1 {
		traderKinds[1].stock = append(traderKinds[1].stock, offer{"goldsword", 1, 160})
	}
}

func cacheLoot() string {
	a := levelAct(run.Level + 1)
	sets := [][]kitItem{
		{{"potion", 2}, {"bomb", 3}},
		{{"torch", 12}, {"berries", 6}, {"coin", 20}},
		{{"copperbar", 6}, {"coal", 6}},
		{{"gem", 2}, {"potion", 1}, {"coin", 15}},
	}
	if a >= 1 {
		sets = append(sets, []kitItem{{"ironbar", 6}, {"coal", 4}}, []kitItem{{"crystal", 6}, {"goldbar", 2}})
	}
	set := sets[rand.Intn(len(sets))]
	s := ""
	for i, k := range set {
		giveItem(k.id, k.n)
		if i > 0 {
			s += ", "
		}
		s += fmt.Sprintf("%d %s", k.n, items[k.id].name)
	}
	return s
}

func openBoonScreen(shrine bool) {
	run.shrine = shrine
	run.Offer = pickBoons(3)
	openScreen(scBoon)
	sfx("open")
}

func takeBoon(id string) {
	applyBoon(id)
	if !run.shrine && run.Pending > 0 {
		run.Pending--
	}
	toast(boonByID(id).name + ": " + boonByID(id).desc)
	if run.Pending > 0 && !run.shrine {
		run.Offer = pickBoons(3) // another level-up waiting
		return
	}
	play()
}

// Called every frame after the menus: move on once the path's stop is done
func runAfterUI() {
	if run.Active && run.Next && cur == scPlaying {
		run.Next = false
		startLevel(run.Level + 1)
	}
}

// ---- The end of a delve ----

var (
	endWin    bool
	endLines  []string
	endUnlock []string
)

func endDelve(win bool) {
	if win {
		prog.Wins++
	}
	prog.Best = max(prog.Best, run.Level)
	saveProgress()
	endWin = win
	mins := int(time.Since(time.Unix(run.Started, 0)).Minutes())
	endLines = []string{
		"Reached " + levelName(run.Level),
		fmt.Sprintf("Level %d  -  %d creatures  -  %d bosses", run.Lvl+1, run.Kills, run.Bosses),
		fmt.Sprintf("%d blocks mined  -  %d minutes", run.Mined, mins),
	}
	endUnlock = nil
	for _, c := range classes {
		if c.open() && !prog.Seen[c.id] && c.id != "delver" {
			endUnlock = append(endUnlock, c.name)
			prog.Seen[c.id] = true
		}
	}
	saveProgress()
	run.Active = false
	deleteWorld("delve")
	world = WorldInfo{}
	selected = -1
	cur = scRunEnd
	clearPointers()
	if win {
		sfx("gem")
	} else {
		sfx("die")
	}
}

func runDied() {
	player.hp = 0
	burst(40, (player.x+player.w/2)/CELL, (player.y+player.h/2)/CELL, [3]int{240, 86, 112}, 2, 2, 40)
	endDelve(false)
}

// Music isn't per act yet; this is where it would change
func setMusicFor() {}

// Violet mist hides everything beyond the ends of the level
func drawLevelEdges(blend func(x, y int, c [3]int, a float64), ox, oy, vw, vh int) {
	if !inDelve() || lvTheme == themeDeep {
		return
	}
	for x := 0; x < vw; x++ {
		wx := ox + x + baseChunk*CW
		d := max(-wx, wx-lvW) // cells beyond the edge (negative: inside)
		if d < -10 {
			continue
		}
		a := 0.25 * (1 + float64(d)/10) // a faint glow just inside...
		if d > 0 {
			a = math.Min(0.94, 0.3+float64(d)/24) // ...thickening into mist beyond
		}
		for y := 0; y < vh; y++ {
			w := 0.06 * math.Sin(float64(y+oy)*0.13+float64(frame)*0.03+float64(wx)*0.2)
			blend(x, y, [3]int{40, 32, 84}, math.Max(0, math.Min(0.95, a+w)))
		}
	}
}
