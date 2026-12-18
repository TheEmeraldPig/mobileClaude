package game

// Screens for delves: choosing a class, the path between levels, level-up boons and the
// end of a delve. Cards are plain buttons with an icon and text drawn over them.

import (
	"fmt"
	"image/color"
	"math"
	"strings"

	"github.com/hajimehoshi/ebiten/v2"
	"github.com/hajimehoshi/ebiten/v2/text/v2"
)

var classSel = "delver"

func openClassScreen() {
	if !classByID(classSel).open() {
		classSel = "delver"
	}
	openScreen(scClass)
}

// A mote in a class's colours, h tall, centred on cx
func drawClassMote(dst *ebiten.Image, c *classInfo, cx, top, h float64, locked bool) {
	sb, sl := pcol['B'], pcol['L']
	pcol['B'], pcol['L'] = c.body, c.light
	if locked {
		pcol['B'], pcol['L'] = [3]int{70, 64, 110}, [3]int{96, 90, 140}
	}
	drawMoteArt(dst, cx, top, h)
	pcol['B'], pcol['L'] = sb, sl
}

func classMenu() {
	r := sheet(940, 480)
	if _, cl := head(r, "CHOOSE YOUR DELVER", false); cl {
		openScreen(scMain)
		return
	}
	cols := 3
	gap := 10.0
	top := r.Y + 56
	bottomH := 64.0
	cw := (r.W - 36 - gap*float64(cols-1)) / float64(cols)
	ch := (r.H - (top - r.Y) - bottomH - gap) / 2
	for i := range classes {
		c := &classes[i]
		x := r.X + 18 + float64(i%cols)*(cw+gap)
		y := top + float64(i/cols)*(ch+gap)
		card := Rect{x, y, cw, ch}
		open := c.open()
		st := styleSlate
		if classSel == c.id {
			st = styleViolet
		}
		if Button(card, "", st, true, nil) {
			if open {
				classSel = c.id
			} else {
				toast(c.name + " is locked: " + c.unlock)
			}
		}
		art := math.Min(ch-30, 110)
		ax := x + 14 + art*16/22/2 + 4
		cc := c
		ops = append(ops, func(dst *ebiten.Image) { drawClassMote(dst, cc, ax, y+(ch-art)/2-4, art, !open) })
		tx := x + 24 + art*16/22
		tw := x + cw - tx - 10
		Text(c.name, tx, y+18, 16, map[bool]color.Color{true: colInk, false: colMuted}[open], text.AlignStart)
		if open {
			pc := colMuted
			if classSel == c.id {
				pc = colInk
			}
			wrapText(c.perk, tx, y+38, tw, 12, pc, text.AlignStart)
			// the kit, as small icons along the bottom (when the card has room)
			for k, it := range c.kit {
				if ch < 110 {
					break
				}
				IconAt(items[it.id].img, tx+float64(k)*24, y+ch-28, 18)
			}
		} else {
			Text("LOCKED", tx, y+38, 11, colDanger, text.AlignStart)
			wrapText(c.unlock, tx, y+56, tw, 12, colMuted, text.AlignStart)
		}
	}
	by := r.Y + r.H - bottomH + 10
	c := classByID(classSel)
	Text(fmt.Sprintf("Delves %d  -  wins %d  -  deepest %s", prog.Runs, prog.Wins, bestName()), r.X+18, by+20, 12, colMuted, text.AlignStart)
	if Button(Rect{r.X + r.W - 238, by, 220, 42}, "Delve as "+c.name, styleGold, true, icoPlay) {
		startDelve(classSel)
	}
}

func bestName() string {
	if prog.Best == 0 {
		return "none yet"
	}
	return levelName(prog.Best)
}

// Three cards in a row; returns the index clicked, or -1
func cardRow(r Rect, top float64, n int, draw func(i int, c Rect)) int {
	gap := 14.0
	cw := (r.W - 36 - gap*float64(n-1)) / float64(n)
	ch := r.Y + r.H - 18 - top
	got := -1
	for i := 0; i < n; i++ {
		c := Rect{r.X + 18 + float64(i)*(cw+gap), top, cw, ch}
		if Button(c, "", styleSlate, true, nil) {
			got = i
		}
		draw(i, c)
	}
	return got
}

func cardText(c Rect, icon, title, desc string) {
	isz := math.Min(40, c.H*0.3)
	IconAt(items[icon].img, c.X+(c.W-isz)/2, c.Y+14, isz)
	Text(title, c.X+c.W/2, c.Y+isz+34, 16, colT, text.AlignCenter)
	wrapText(desc, c.X+c.W/2, c.Y+isz+58, c.W-20, 13, colInk, text.AlignCenter)
}

func roadMenu() {
	r := sheet(760, 270)
	Title("THE PATH SPLITS", r.X+18, r.Y+28)
	next := run.Level + 1
	nt := "Next: " + levelName(next)
	if isBossLevel(next) {
		nt += "  -  boss: " + acts[levelAct(next)].boss
	}
	if levelAct(next) != levelAct(run.Level) {
		nt = "Next: a new land, " + levelName(next)
	}
	Text(nt, r.X+18, r.Y+56, 13, colMuted, text.AlignStart)
	Text(fmt.Sprintf("%d coins", coins()), r.X+r.W-18, r.Y+28, 14, colT, text.AlignEnd)
	if i := cardRow(r, r.Y+76, len(run.Offer), func(i int, c Rect) {
		p := pathByID(run.Offer[i])
		desc := p.desc
		if p.id == "camp" {
			desc = fmt.Sprintf("%s (%d/%d)", desc, (player.hp+1)/2, player.maxHP/2)
		}
		cardText(c, p.icon, p.name, desc)
	}); i >= 0 {
		takePath(run.Offer[i])
	}
}

func boonMenu() {
	r := sheet(760, 270)
	title := "LEVEL UP!"
	sub := fmt.Sprintf("Level %d. Choose a boon", run.Lvl+1)
	if run.shrine {
		title, sub = "THE SHRINE", "It offers a blessing. Choose one"
	}
	Title(title, r.X+18, r.Y+28)
	Text(sub, r.X+18, r.Y+56, 13, colMuted, text.AlignStart)
	if i := cardRow(r, r.Y+76, len(run.Offer), func(i int, c Rect) {
		b := boonByID(run.Offer[i])
		desc := b.desc
		if n := run.Boons[b.id]; n > 0 {
			desc += fmt.Sprintf(" (have %d)", n)
		}
		cardText(c, b.icon, b.name, desc)
	}); i >= 0 {
		takeBoon(run.Offer[i])
	}
}

func runEndMenu() {
	r := sheet(600, 300)
	title := "THE DELVE ENDS"
	if endWin {
		title = "VICTORY! THE DEPTHS ARE CLEAR"
	}
	Title(title, r.X+18, r.Y+28)
	y := r.Y + 66
	for _, l := range endLines {
		Text(l, r.X+18, y, 15, colInk, text.AlignStart)
		y += 26
	}
	if len(endUnlock) > 0 {
		Text("Unlocked: "+strings.Join(endUnlock, ", "), r.X+18, y+6, 15, colT, text.AlignStart)
	}
	bw := (r.W - 36 - 14) / 2
	by := r.Y + r.H - 58
	if Button(Rect{r.X + 18, by, bw, 40}, "Delve again", styleGold, true, icoPlay) {
		openClassScreen()
	}
	if Button(Rect{r.X + 32 + bw, by, bw, 40}, "Main menu", styleSlate, true, icoHome) {
		openScreen(scMain)
	}
}

// The delve's part of the HUD: where you are, experience, the boss and the way to the portal
func runHUD() string {
	if !inDelve() {
		return ""
	}
	// experience bar under the hearts
	need := xpNeed(run.Lvl)
	frac := float64(run.XP) / float64(need)
	lvl := run.Lvl + 1
	ops = append(ops, func(dst *ebiten.Image) {
		x, y, w := 14.0, 36.0, 90.0
		fill(dst, x, y, w, 7, colO)
		fill(dst, x+1, y+1, (w-2)*frac, 5, colT)
		drawText(dst, fmt.Sprintf("Lv %d", lvl), x+w+8, y+4, textOpt{size: 11, col: colT, shadow: true})
	})
	// the boss's health across the top
	if b := currentBoss(); b != nil && b.hp > 0 {
		f := float64(b.hp) / float64(b.maxHP)
		name := b.name
		ops = append(ops, func(dst *ebiten.Image) {
			w := math.Min(420, logicalW*0.45)
			x, y := (logicalW-w)/2, 66.0
			drawText(dst, name, logicalW/2, y-12, textOpt{size: 13, col: colInk, align: text.AlignCenter, shadow: true})
			fill(dst, x, y, w, 10, colO)
			fill(dst, x+2, y+2, (w-4)*f, 6, color.NRGBA{240, 86, 112, 255})
		})
	}
	// an arrow to the portal when it's off screen
	px := (float64(portalLX()*CELL)-cam.x)*zoom + 0
	py := (float64((run.PortalY-10)*CELL)-cam.y)*zoom + 0
	if px < 0 || px > logicalW || py < 0 || py > logicalH {
		cx, cy := logicalW/2, logicalH/2
		ang := math.Atan2(py-cy, px-cx)
		rx, ry := logicalW/2-40, logicalH/2-60
		if isTouch {
			rx = logicalW/2 - 100 // clear of the buttons at the side
		}
		t := math.Min(rx/math.Max(0.001, math.Abs(math.Cos(ang))), ry/math.Max(0.001, math.Abs(math.Sin(ang))))
		ax, ay := cx+math.Cos(ang)*t, cy+math.Sin(ang)*t
		col := colT
		if !portalOpen() {
			col = colDanger
		}
		dist := int(math.Abs(float64(portalLX()) - (player.x+player.w/2)/CELL))
		ops = append(ops, func(dst *ebiten.Image) {
			for k := 0; k < 8; k++ { // a little pixel arrow head
				for j := -k / 2; j <= k/2; j++ {
					bx := ax + math.Cos(ang)*float64(8-k)*2 - math.Sin(ang)*float64(j)*2
					by := ay + math.Sin(ang)*float64(8-k)*2 + math.Cos(ang)*float64(j)*2
					fill(dst, bx, by, 2.5, 2.5, col)
				}
			}
			drawText(dst, fmt.Sprintf("%dm", dist/2), ax-math.Cos(ang)*22, ay-math.Sin(ang)*22, textOpt{size: 11, col: col, align: text.AlignCenter, shadow: true})
		})
	}
	s := levelName(run.Level)
	if isBossLevel(run.Level) && !bossDown {
		s += "  -  boss"
	}
	return s + fmt.Sprintf("  -  %d coins", coins())
}
