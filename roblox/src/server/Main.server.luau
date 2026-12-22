local DataStoreService = game:GetService("DataStoreService")
local Lighting = game:GetService("Lighting")
local PhysicsService = game:GetService("PhysicsService")
local Players = game:GetService("Players")
local ReplicatedStorage = game:GetService("ReplicatedStorage")

local Shared = ReplicatedStorage.Shared
local Remotes = ReplicatedStorage.Remotes
local Config = require(Shared.Config)
local City = require(Shared.City)
local Scoring = require(Shared.Scoring)
local CityBuilder = require(script.Parent.CityBuilder)
local CarBuilder = require(script.Parent.CarBuilder)
local Peds = require(script.Parent.Peds)

---------------------------------------------------------------- world
PhysicsService:RegisterCollisionGroup("Car")
PhysicsService:RegisterCollisionGroup("Ragdoll")
PhysicsService:CollisionGroupSetCollidable("Car", "Ragdoll", false)
PhysicsService:CollisionGroupSetCollidable("Ragdoll", "Ragdoll", false)

Lighting.ClockTime = 15
Lighting.Brightness = 2.5
Lighting.OutdoorAmbient = Color3.fromRGB(140, 140, 160)

CityBuilder.build(workspace)
CityBuilder.crates(workspace)
local carFolder = Instance.new("Folder")
carFolder.Name = "Cars"
carFolder.Parent = workspace

local crossings = City.crossings()
local sessions = {} -- player -> { car, combo, lastHit, loaded, lastSpawn }

---------------------------------------------------------------- saving
-- Saving needs a published game; in an unpublished test it is simply skipped.
local store
pcall(function()
	store = DataStoreService:GetDataStore("BonkCity_v1")
end)

local function load(player, session)
	if not store then
		return
	end
	local ok, data = pcall(function()
		return store:GetAsync("p" .. player.UserId)
	end)
	if not ok then
		warn("Could not load saved points; this visit will not be saved.", data)
		return
	end
	session.loaded = true -- never overwrite a save we failed to read
	if type(data) == "table" then
		player:SetAttribute("Points", player:GetAttribute("Points") + (data.points or 0))
		local spec = Config.carByName(data.car)
		if spec and player:GetAttribute("Points") >= spec.unlock then
			player:SetAttribute("Car", spec.name)
		end
	end
end

local function save(player)
	local session = sessions[player]
	if not (store and session and session.loaded) then
		return
	end
	local ok, problem = pcall(function()
		store:SetAsync("p" .. player.UserId, {
			points = player:GetAttribute("Points"),
			car = player:GetAttribute("Car"),
		})
	end)
	if not ok then
		warn("Could not save points for", player.Name, problem)
	end
end

---------------------------------------------------------------- cars
local function carInfo(session)
	local car = session.car
	local root = car and car.Parent and car.PrimaryPart
	if not root then
		return nil
	end
	return { position = root.Position, velocity = root.AssemblyLinearVelocity, spec = Config.carByName(car:GetAttribute("Spec")) }
end

local function allCars()
	local list = {}
	for _, session in sessions do
		local info = carInfo(session)
		if info then
			table.insert(list, info)
		end
	end
	return list
end

-- The crossing furthest from every other car
local function spawnPoint(): Vector3
	local cars = allCars()
	local best, bestGap = crossings[1], -1
	for _, spot in crossings do
		local gap = 1000 + math.random() * 50
		for _, car in cars do
			gap = math.min(gap, (car.position - spot).Magnitude)
		end
		if gap > bestGap then
			best, bestGap = spot, gap
		end
	end
	return best
end

local function spawnCar(player)
	local session = sessions[player]
	local character = player.Character
	local humanoid = character and character:FindFirstChildOfClass("Humanoid")
	if not (session and humanoid and humanoid.Health > 0 and character:FindFirstChild("HumanoidRootPart")) then
		return
	end
	session.lastSpawn = os.clock()
	if session.car then
		session.car:Destroy()
		session.car = nil
	end
	local car = CarBuilder.build(Config.carByName(player:GetAttribute("Car")), spawnPoint())
	car:SetAttribute("Owner", player.UserId)
	car.Parent = carFolder
	session.car = car
	humanoid.Sit = false
	-- No jumping: it would throw you out of the car (this also hides the phone jump button)
	humanoid.JumpPower = 0
	humanoid.JumpHeight = 0
	task.wait() -- let the old seat let go first
	if session.car ~= car or not character.Parent then
		return
	end
	for _, p in character:GetDescendants() do
		if p:IsA("BasePart") then
			p.Massless = true -- avatars of any size drive the same
		end
	end
	character:PivotTo(car.Seat.CFrame + Vector3.new(0, 3, 0))
	car.Seat:Sit(humanoid)
	car.PrimaryPart:SetNetworkOwner(player)
end

-- Anyone who ends up outside their car gets a new one
local function checkSeats()
	for player, session in sessions do
		local character = player.Character
		local humanoid = character and character:FindFirstChildOfClass("Humanoid")
		if humanoid and humanoid.Health > 0 and os.clock() - (session.lastSpawn or 0) > 2 then
			local seat = session.car and session.car.Parent and session.car:FindFirstChild("Seat")
			if not seat or seat.Occupant ~= humanoid then
				task.spawn(spawnCar, player)
			end
		end
	end
end

---------------------------------------------------------------- players
local function addPlayer(player)
	if sessions[player] then
		return
	end
	local session = { combo = 0 }
	sessions[player] = session
	player:SetAttribute("Points", 0)
	player:SetAttribute("Car", Config.CARS[1].name)

	local stats = Instance.new("Folder")
	stats.Name = "leaderstats"
	local round = Instance.new("IntValue")
	round.Name = "Round"
	round.Parent = stats
	local total = Instance.new("IntValue")
	total.Name = "Points"
	total.Parent = stats
	stats.Parent = player
	player:GetAttributeChangedSignal("Points"):Connect(function()
		total.Value = player:GetAttribute("Points")
	end)

	load(player, session)

	local function onCharacter(character)
		character:WaitForChild("HumanoidRootPart", 10)
		character:WaitForChild("Humanoid", 10)
		task.wait(0.3) -- let the avatar finish loading in
		if player.Character == character then
			spawnCar(player)
		end
	end
	player.CharacterAdded:Connect(onCharacter)
	if player.Character then
		task.spawn(onCharacter, player.Character)
	end
end

Players.PlayerAdded:Connect(addPlayer)
for _, player in Players:GetPlayers() do
	task.spawn(addPlayer, player)
end

Players.PlayerRemoving:Connect(function(player)
	save(player)
	local session = sessions[player]
	sessions[player] = nil
	if session and session.car then
		session.car:Destroy()
	end
end)

game:BindToClose(function()
	local left = 0
	for player in sessions do
		left += 1
		task.spawn(function()
			save(player)
			left -= 1
		end)
	end
	while left > 0 do
		task.wait()
	end
end)

---------------------------------------------------------------- messages from players
Remotes.Ready.OnServerEvent:Connect(function(player)
	local session = sessions[player]
	if session and not session.ready then
		session.ready = true
		Peds.sendAll(player)
	end
end)

Remotes.PedHit.OnServerEvent:Connect(function(player, id)
	local session = sessions[player]
	local car = session and carInfo(session)
	if not car then
		return
	end
	local kind, position = Peds.tryHit(player, id, car, workspace:GetServerTimeNow())
	if not kind then
		return
	end
	for _, other in Players:GetPlayers() do
		if other ~= player then
			Remotes.PedHit:FireClient(other, id, car.velocity)
		end
	end
	if workspace:GetAttribute("Phase") ~= "Play" then
		return
	end
	local points, multiplier = Scoring.hit(session, kind.points, os.clock())
	player.leaderstats.Round.Value += points
	player:SetAttribute("Points", player:GetAttribute("Points") + points)
	Remotes.Scored:FireClient(player, points, multiplier, kind.name, position)
end)

Remotes.ChooseCar.OnServerEvent:Connect(function(player, name)
	local session = sessions[player]
	local spec = Config.carByName(name)
	if not (session and spec) or player:GetAttribute("Points") < spec.unlock then
		return
	end
	if os.clock() - (session.lastSpawn or 0) < 1 then
		return
	end
	player:SetAttribute("Car", spec.name)
	spawnCar(player)
end)

Remotes.ResetCar.OnServerEvent:Connect(function(player)
	local session = sessions[player]
	if session and os.clock() - (session.lastSpawn or 0) > 2 then
		spawnCar(player)
	end
end)

---------------------------------------------------------------- loops
task.spawn(function()
	while true do
		Peds.step(allCars(), workspace:GetServerTimeNow())
		checkSeats()
		task.wait(0.2)
	end
end)

while true do
	-- Play
	for player in sessions do
		local stats = player:FindFirstChild("leaderstats")
		if stats then
			stats.Round.Value = 0
		end
	end
	CityBuilder.crates(workspace)
	workspace:SetAttribute("EndsAt", workspace:GetServerTimeNow() + Config.ROUND_TIME)
	workspace:SetAttribute("Phase", "Play")
	task.wait(Config.ROUND_TIME)

	-- Results
	workspace:SetAttribute("EndsAt", workspace:GetServerTimeNow() + Config.BREAK_TIME)
	workspace:SetAttribute("Phase", "Break")
	local ranking = {}
	for player, session in sessions do
		session.combo, session.lastHit = 0, nil
		local stats = player:FindFirstChild("leaderstats")
		if stats then
			table.insert(ranking, { name = player.DisplayName, score = stats.Round.Value })
		end
		task.spawn(save, player)
	end
	table.sort(ranking, function(a, b)
		return a.score > b.score
	end)
	Remotes.RoundOver:FireAllClients(ranking)
	task.wait(Config.BREAK_TIME)
end
