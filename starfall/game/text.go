package game

import (
	"image"
	"image/color"
	"math"

	"github.com/hajimehoshi/ebiten/v2"
	"golang.org/x/image/font"
	"golang.org/x/image/font/opentype"
	"golang.org/x/image/math/fixed"
)

// Text is drawn from hard-edged glyphs: each size is rasterised once with its edges cut to
// on or off, so letters stay crisp pixel art at any scale.

type glyph struct {
	img    *ebiten.Image
	x, y   int // offset from the pen position on the baseline
	adv    int
	filled bool
}

type glyphSet struct {
	face      font.Face
	m         map[rune]*glyph
	asc, desc int
}

var (
	fontData, _ = opentype.Parse(pixelFont)
	glyphSets   = map[int]*glyphSet{}
)

func glyphsAt(px int) *glyphSet {
	if gs := glyphSets[px]; gs != nil {
		return gs
	}
	f, _ := opentype.NewFace(fontData, &opentype.FaceOptions{Size: float64(px), DPI: 72, Hinting: font.HintingFull})
	m := f.Metrics()
	gs := &glyphSet{face: f, m: map[rune]*glyph{}, asc: m.CapHeight.Round(), desc: 0}
	glyphSets[px] = gs
	return gs
}

func (gs *glyphSet) get(r rune) *glyph {
	if gl := gs.m[r]; gl != nil {
		return gl
	}
	gl := &glyph{}
	dr, mask, mp, adv, ok := gs.face.Glyph(fixed.P(0, 0), r)
	gl.adv = adv.Round()
	if ok && !dr.Empty() {
		im := image.NewRGBA(image.Rect(0, 0, dr.Dx(), dr.Dy()))
		for y := 0; y < dr.Dy(); y++ {
			for x := 0; x < dr.Dx(); x++ {
				if _, _, _, a := mask.At(mp.X+x, mp.Y+y).RGBA(); a >= 0x7000 {
					im.SetRGBA(x, y, color.RGBA{255, 255, 255, 255})
					gl.filled = true
				}
			}
		}
		gl.img, gl.x, gl.y = ebiten.NewImageFromImage(im), dr.Min.X, dr.Min.Y
	}
	gs.m[r] = gl
	return gl
}

func (gs *glyphSet) width(s string) int {
	w := 0
	for _, r := range s {
		w += gs.get(r).adv
	}
	return w
}

// text draws s with its vertical middle at y; align 0 left, 1 centre, 2 right.
func (g *Game) text(dst *ebiten.Image, s string, x, y, size float64, c color.Color, align int) {
	gs := glyphsAt(max(6, int(math.Round(size))))
	px := math.Round(x) - math.Round(float64(gs.width(s)*align)/2)
	base := math.Round(y) + math.Round(float64(gs.asc)/2)
	_, _, _, a := c.RGBA()
	sh := math.Max(1, math.Round(size*.08))
	for pass := 0; pass < 2; pass++ {
		pen := px
		for _, r := range s {
			gl := gs.get(r)
			if gl.filled {
				op := &ebiten.DrawImageOptions{}
				op.GeoM.Translate(pen+float64(gl.x), base+float64(gl.y))
				if pass == 0 {
					op.GeoM.Translate(sh, sh)
					op.ColorScale.Scale(0, 0, 0, float32(a)/0xffff*.5)
				} else {
					op.ColorScale.ScaleWithColor(c)
				}
				dst.DrawImage(gl.img, op)
			}
			pen += float64(gl.adv)
		}
	}
}
