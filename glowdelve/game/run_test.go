package game

import "testing"

// Every delve level must come out the same each time it's built, whatever was built before,
// so a saved level reloads exactly and seeds can be shared.
func TestLevelsRepeat(t *testing.T) {
	defer func() { lvW, lvTheme, run = 0, 0, RunState{} }()
	for _, theme := range []int{themeGreen, themeDunes, themeDeep} {
		run.Level = 1 + theme*levelsPerAct
		lvW, lvTheme = CW*6, theme
		seedN = seedFrom("delve-test-" + string(rune('a'+theme)))
		var first [8][]uint8
		for cx := -1; cx < 7; cx++ {
			first[cx+1] = genChunk(cx)
		}
		for cx := 6; cx >= -1; cx-- {
			again := genChunk(cx)
			for i := range again {
				if again[i] != first[cx+1][i] {
					t.Fatalf("theme %d chunk %d differs at %d", theme, cx, i)
				}
			}
		}
		// the deep levels are sealed in bedrock outside the band and beyond the ends
		if theme == themeDeep {
			if first[0][100*CW] != BEDROCK || first[1][(deepTop-20)*CW] != BEDROCK {
				t.Fatalf("deep level not sealed")
			}
		}
	}
}
