-- A person's movement is one straight walk: from a to b, starting at t0.
-- The server only sends these walks; both sides work out the position.
local PedPath = {}

function PedPath.position(walk, now: number): (Vector3, boolean)
	local distance = (walk.b - walk.a).Magnitude
	local travelled = math.max(0, now - walk.t0) * walk.speed
	if distance < 0.01 or travelled >= distance then
		return walk.b, true
	end
	return walk.a:Lerp(walk.b, travelled / distance), false
end

return PedPath
