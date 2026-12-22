-- Every number worth tweaking lives here.
local Config = {}

-- Rounds (seconds)
Config.ROUND_TIME = 150
Config.BREAK_TIME = 12

-- Combo: keep hitting people within this many seconds to raise the multiplier
Config.COMBO_WINDOW = 3
Config.MAX_MULTIPLIER = 5

-- People
Config.PED_COUNT = 90
Config.PED_RESPAWN = 3
Config.PANIC_RANGE = 45 -- people start running when a fast car gets this close
Config.HIT_SPEED = 14 -- slowest speed that still sends someone flying

-- weight = how common, scale = size, tint = shirt colour (nil = random)
Config.PEDS = {
	{ name = "Walker", points = 10, weight = 60, speed = 7, scale = 1 },
	{ name = "Jogger", points = 20, weight = 24, speed = 15, scale = 0.95, tint = Color3.fromRGB(80, 220, 255) },
	{ name = "Big Bob", points = 40, weight = 12, speed = 5, scale = 1.6, tint = Color3.fromRGB(255, 120, 60) },
	{ name = "GOLDEN GUY", points = 150, weight = 4, speed = 20, scale = 1.1, tint = Color3.fromRGB(255, 205, 40), gold = true },
}

-- Cars unlock once your all-time points reach `unlock`.
Config.CARS = {
	{ name = "Beater", unlock = 0, speed = 80, accel = 55, turn = 2.3, width = 6.5, length = 12, wheel = 1.3, color = Color3.fromRGB(230, 70, 60) },
	{ name = "Pickup", unlock = 2000, speed = 90, accel = 60, turn = 2.2, width = 8, length = 15, wheel = 1.6, color = Color3.fromRGB(60, 130, 230) },
	{ name = "Racer", unlock = 8000, speed = 125, accel = 85, turn = 2.6, width = 7, length = 14, wheel = 1.2, color = Color3.fromRGB(90, 220, 90) },
	{ name = "Monster", unlock = 25000, speed = 105, accel = 80, turn = 2.4, width = 10, length = 16, wheel = 2.8, color = Color3.fromRGB(150, 70, 220) },
	{ name = "Gold Bus", unlock = 75000, speed = 120, accel = 90, turn = 2.2, width = 12, length = 26, wheel = 2, color = Color3.fromRGB(255, 200, 40) },
}

function Config.carByName(name)
	for _, car in Config.CARS do
		if car.name == name then
			return car
		end
	end
	return nil
end

return Config
