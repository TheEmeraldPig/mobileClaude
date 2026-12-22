-- Combo maths. `state` is any table; it stores the current combo.
local Config = require(script.Parent.Config)
local Scoring = {}

function Scoring.hit(state, basePoints: number, now: number): (number, number)
	if state.lastHit and now - state.lastHit <= Config.COMBO_WINDOW then
		state.combo += 1
	else
		state.combo = 1
	end
	state.lastHit = now
	local multiplier = math.min(state.combo, Config.MAX_MULTIPLIER)
	return basePoints * multiplier, multiplier
end

return Scoring
