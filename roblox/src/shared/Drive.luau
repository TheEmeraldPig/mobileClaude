-- Arcade car handling: pure maths, no Roblox instances.
local Drive = {}

-- Next forward speed. throttle is -1..1.
function Drive.speed(current: number, throttle: number, boosting: boolean, car, dt: number): number
	local cruise: number, power: number = car.speed, car.accel
	local top = cruise * (if boosting then 1.5 else 1)
	local accel = power * (if boosting then 2 else 1)
	if boosting then
		throttle = 1
	end
	if math.abs(throttle) < 0.05 then
		-- Coast to a stop
		local drag = 25 * dt
		return if math.abs(current) <= drag then 0 else current - math.sign(current) * drag
	end
	local target = if throttle > 0 then top * throttle else cruise * 0.45 * throttle
	-- Braking bites harder than accelerating
	if current * throttle < 0 then
		accel *= 2.5
	end
	if current < target then
		return math.min(target, current + accel * dt)
	end
	return math.max(target, current - accel * dt)
end

-- Turn rate in radians per second. Positive steer = right = negative yaw.
function Drive.yaw(forwardSpeed: number, steer: number, car): number
	return -steer * car.turn * math.clamp(forwardSpeed / 30, -1, 1)
end

return Drive
