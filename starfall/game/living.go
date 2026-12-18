package game

import (
	"image/color"
	"math"
	"math/rand"

	"github.com/hajimehoshi/ebiten/v2"
)

// The living world: drifting pollen, spores, embers and dust, falling leaves, grass that sways and
// bends as you walk through it, butterflies, and the camp's tents and fire.

func (g *Game) updateAmbient(dt float64) {
	l := g.lv
	vw, vh := float64(g.W)/g.ts, float64(g.H)/g.ts
	if len(g.amb) < 70 && rand.Float64() < dt*25 {
		x := g.camX + rand.Float64()*vw
		p := Part{X: x, Y: g.camY + rand.Float64()*vh, Max: 3 + rand.Float64()*3, Size: 1}
		switch {
		case l.kind == lkCave:
			p.Col, p.VY = rgb(0x8a8078), .1
		case l.biome == 0:
			p.Col, p.VY = rgb(0xfff0a0), .25
		case l.biome == 1:
			p.Col, p.VY, p.Grav = rgb(0x90ffe0), -.5, 1
		case l.biome == 2:
			p.Y, p.Col, p.VY, p.Grav = l.ground(x)-.2, rgb(0xff9040), -1.4, 1
		default: // sparks from the camp fire
			p.X, p.Y, p.Col, p.VY, p.Grav, p.Max = 26+rand.Float64()-.5, l.ground(26)-.6, rgb(0xffb050), -2.5, 1, 1.5
		}
		g.amb = append(g.amb, p)
	}
	if l.kind != lkCave && (l.biome == 0 || l.biome == 3) { // leaves fall from trees
		for _, nd := range l.nodes {
			if nd.K == nTree && math.Abs(nd.X-g.camX-vw/2) < vw/2 && rand.Float64() < dt*.25 {
				c := []color.RGBA{rgb(0x4ea64a), rgb(0x8ac040), rgb(0xd8a040)}[rand.Intn(3)]
				g.amb = append(g.amb, Part{X: nd.X + rand.Float64()*4 - 2, Y: nd.Y - 4 - rand.Float64()*2, VY: .9, Max: 6, Size: 2, Col: c})
			}
		}
	}
	for i := 0; i < len(g.amb); i++ {
		p := &g.amb[i]
		p.Life += dt
		p.X += (p.VX + math.Sin(p.Life*2+p.Max*7)*.6) * dt
		p.Y += p.VY * dt
		if p.Life > p.Max || p.Size == 2 && p.Y > l.ground(p.X) {
			g.amb = append(g.amb[:i], g.amb[i+1:]...)
			i--
		}
	}
}

// drawAmbient draws the drifting particles: glowing ones only if glowing is set.
func (g *Game) drawAmbient(dst *ebiten.Image, glowing bool) {
	for pass := 0; pass < 2; pass++ { // pixels, then glows, so each pass draws in one batch
		for _, p := range g.amb {
			if (p.Grav == 1) != glowing || pass == 1 && !glowing {
				continue
			}
			a := math.Sin(math.Pi * p.Life / p.Max)
			x, y := math.Round(g.sx(p.X)), math.Round(g.sy(p.Y))
			if pass == 0 {
				img(dst, whiteImg, x, y, p.Size, 1, alpha(p.Col, a))
			} else {
				glow(dst, x, y, g.ts*.4, p.Col, a*.4)
			}
		}
	}
}

// drawLiving draws swaying grass and butterflies over the ground.
func (g *Game) drawLiving(dst *ebiten.Image) {
	l, ts := g.lv, g.ts
	if l.kind == lkCave || l.biome == 2 {
		return
	}
	gc := shade(biomes[l.biome].Grass, 1.15)
	px := g.pl.X + g.pl.W/2
	for X := math.Floor(g.camX * artPx); X < g.camX*artPx+float64(g.W); X++ {
		xi := int(X)
		if xi%3 != 0 || hash(xi, 9, 4) < .5 {
			continue
		}
		x := X / artPx
		i := min(len(l.hs)-2, max(1, int(x*res)))
		if math.Abs(l.hs[i+1]-l.hs[i-1])*res/2 > 1.1 {
			continue
		}
		h := 2 + math.Floor(hash(xi, 8, 4)*3)
		sway := math.Round(math.Sin(g.time*2.2+x*.8) * .8)
		if d := x - px; math.Abs(d) < .7 && math.Abs(g.pl.Y+g.pl.H-l.ground(x)) < .3 {
			sway = math.Copysign(1, d) // pushed aside as you walk through
		}
		bx, by := math.Round(g.sx(x)), math.Round(g.sy(l.ground(x)))
		lo := math.Floor(h / 2)
		img(dst, whiteImg, bx, by-lo, 1, lo, gc)
		img(dst, whiteImg, bx+sway, by-h, 1, h-lo, gc)
	}
	if l.biome == 0 { // butterflies
		vw := float64(g.W) / ts
		for i := 0; i < 4; i++ {
			x := g.camX + math.Mod(float64(i)*13.7+g.time*.5*float64(1+i%2), vw)
			y := l.ground(x) - 1.2 - math.Abs(math.Sin(g.time*1.7+float64(i)))*1.4
			c := []color.RGBA{rgb(0xff90c0), rgb(0xffe060), rgb(0xf0f0ff), rgb(0x80b0ff)}[i]
			blit(dst, spr([]string{"fly1", "fly2"}[int(g.time*10+float64(i))%2], c), g.sx(x), g.sy(y), 1, false, 1)
		}
	}
}

var npcLook = []map[byte]color.RGBA{
	{'t': rgb(0x7a4aa8), 'T': rgb(0x56347a), 'r': rgb(0xf2c84a), 'R': rgb(0xb08a2a), 'h': rgb(0x8a8a90), 'H': rgb(0xb0b0b8)},
	{'t': rgb(0x8a6a3a), 'T': rgb(0x644a28), 'r': rgb(0x4aa84a), 'R': rgb(0x2e7a34), 'h': rgb(0x2a2228), 'H': rgb(0x46383e)},
}

// drawCamp draws a station (a tent with its keeper) or the camp fire.
func (g *Game) drawCamp(dst *ebiten.Image, nd *Node) {
	x, y := g.sx(nd.X), g.sy(nd.Y)
	if nd.K == nFire {
		blit(dst, spr([]string{"fire1", "fire2"}[int(g.time*8)%2], color.RGBA{}), x, y+1, 1, false, 1)
		return
	}
	blit(dst, g.tents[nd.Ore], x, y+1, 1, false, 1)
	look := npcLook[nd.Ore]
	f := g.pl.X < nd.X
	blit(dst, spr("hstand", color.RGBA{}, look), x+20, y, 1, f, 1)
	blit(dst, spr("htop", color.RGBA{}, look), x+20, y-10+float64(int(g.time*1.5)%2), 1, f, 1)
}

// makeTent draws a striped tent.
func makeTent(c color.RGBA) *ebiten.Image {
	const w, h = 46, 32
	cv := newCanvas(w, h)
	for y := 0; y < h; y++ {
		hw := float64(y)*.7 + 1
		for x := 0; x < w; x++ {
			d := float64(x) - w/2
			if math.Abs(d) > hw {
				continue
			}
			k := []float64{1, .78}[int(math.Floor((d+40)/4))%2]
			switch {
			case math.Abs(d) > hw-1 || y == h-1:
				k = .3
			case math.Abs(d) < float64(y-14)*.45: // the doorway
				k = .18
			case d > hw*.5:
				k *= .85
			}
			cv.SetRGBA(x, y, shade(c, k))
		}
	}
	return cv.img()
}

// makeWall draws a cave's back wall, tiling every 128 pixels.
func makeWall(soil color.RGBA) *ebiten.Image {
	const n = 128
	cv := newCanvas(n, n)
	per := func(x, y, sc float64, s int) float64 { // noise that wraps around the tile
		a, b := noise(x/sc, y/sc, s), noise((x-n)/sc, y/sc, s)
		c, d := noise(x/sc, (y-n)/sc, s), noise((x-n)/sc, (y-n)/sc, s)
		u, v := x/n, y/n
		return (a*(1-u)+b*u)*(1-v) + (c*(1-u)+d*u)*v
	}
	for y := 0; y < n; y++ {
		for x := 0; x < n; x++ {
			v := per(float64(x), float64(y), 6, 30)
			k := []float64{.3, .36, .41, .46}[min(3, int(v*4))]
			if per(float64(x), float64(y), 3, 31) > .7 {
				k = .52
			}
			cv.SetRGBA(x, y, shade(soil, k))
		}
	}
	return cv.img()
}

// drawCave draws a cave mouth, half hidden behind bushes, and a marker if you are close or your
// owl spotted it.
func (g *Game) drawCave(dst *ebiten.Image, nd *Node) {
	x, y := g.sx(nd.X), g.sy(nd.Y)
	blit(dst, g.mouth, x, y+3, 1, false, 1)
	cx, _ := center(&g.pl)
	if g.hasPet("Owl") || math.Abs(cx-nd.X) < 5 {
		by := y - 40 + math.Round(math.Sin(g.time*4)*2)
		for i := 0; i < 3; i++ {
			img(dst, whiteImg, math.Round(x)-float64(i), by-float64(i)*2, float64(i*2+1), 1, gold)
		}
		glow(dst, x, by, 10, gold, .4)
	}
}

// makeMouth draws a dark cave opening in a rock face with bushes in front.
func makeMouth(stone color.RGBA) *ebiten.Image {
	cv := newCanvas(48, 40)
	cv.blob(0, 0, 48, 40, 50, ell(24, 30, 20, 16), stone, true)
	hole := ell(24, 34, 11, 13)
	for y := 0; y < 40; y++ {
		for x := 0; x < 48; x++ {
			if hole(float64(x), float64(y)) > 0 {
				cv.SetRGBA(x, y, color.RGBA{14, 10, 18, 255})
			}
		}
	}
	for i, bx := range []float64{9, 39, 15} {
		cv.blob(0, 0, 48, 40, 60+i, ell(bx, 34, 8, 6), rgb(0x3c8c42), true)
	}
	return cv.img()
}
