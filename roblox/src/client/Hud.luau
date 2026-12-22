-- All on-screen text and buttons, built in code.
local Players = game:GetService("Players")
local ReplicatedStorage = game:GetService("ReplicatedStorage")
local TweenService = game:GetService("TweenService")
local Config = require(ReplicatedStorage.Shared.Config)
local Remotes = ReplicatedStorage.Remotes

local Hud = {}

local player = Players.LocalPlayer
local GOLD = Color3.fromRGB(255, 210, 60)
local DARK = Color3.fromRGB(30, 28, 45)
local WHITE = Color3.new(1, 1, 1)

local gui = Instance.new("ScreenGui")
gui.Name = "BonkHud"
gui.ResetOnSpawn = false
gui.Parent = player:WaitForChild("PlayerGui")

-- Everything shrinks together on small phone screens
local scales = {}
local function scaled(object)
	local scale = Instance.new("UIScale")
	scale.Parent = object
	table.insert(scales, scale)
end
local function resize()
	local height = workspace.CurrentCamera.ViewportSize.Y
	for _, scale in scales do
		scale.Scale = math.clamp(height / 700, 0.55, 1.2)
	end
end

local function make(class: string, parent, props)
	local object = Instance.new(class) :: any
	for key, value in props do
		object[key] = value
	end
	object.Parent = parent
	return object
end

local function box(class, parent, props)
	props.BackgroundColor3 = props.BackgroundColor3 or DARK
	props.BorderSizePixel = 0
	local object = make(class, parent, props)
	make("UICorner", object, { CornerRadius = UDim.new(0, 12) })
	return object
end

local function text(class, parent, props)
	props.Font = Enum.Font.FredokaOne
	props.TextColor3 = props.TextColor3 or WHITE
	props.BackgroundTransparency = props.BackgroundTransparency or 1
	local object = make(class, parent, props)
	make("UIStroke", object, { Thickness = 2, Color = Color3.new(0, 0, 0), ApplyStrokeMode = Enum.ApplyStrokeMode.Contextual })
	return object
end

---------------------------------------------------------------- score, time, combo
local top = box("Frame", gui, {
	AnchorPoint = Vector2.new(0.5, 0), Position = UDim2.new(0.5, 0, 0, 6), Size = UDim2.fromOffset(300, 76), BackgroundTransparency = 0.25,
})
scaled(top)
local scoreLabel = text("TextLabel", top, { Size = UDim2.new(0.6, 0, 1, 0), TextSize = 44, Text = "0", TextColor3 = GOLD })
local timeLabel = text("TextLabel", top, { Position = UDim2.fromScale(0.6, 0), Size = UDim2.new(0.4, 0, 1, 0), TextSize = 32, Text = "" })

local comboLabel = text("TextLabel", gui, {
	AnchorPoint = Vector2.new(0.5, 0), Position = UDim2.new(0.5, 0, 0.14, 0), Size = UDim2.fromOffset(300, 50), TextSize = 40, Text = "", TextColor3 = Color3.fromRGB(255, 120, 60),
})
scaled(comboLabel)

---------------------------------------------------------------- speed and boost
local bottom = make("Frame", gui, {
	AnchorPoint = Vector2.new(0.5, 1), Position = UDim2.new(0.5, 0, 1, -12), Size = UDim2.fromOffset(260, 66), BackgroundTransparency = 1,
})
scaled(bottom)
local speedLabel = text("TextLabel", bottom, { Size = UDim2.new(1, 0, 0, 38), TextSize = 32, Text = "0 mph" })
local bar = box("Frame", bottom, { Position = UDim2.fromOffset(0, 42), Size = UDim2.new(1, 0, 0, 22) })
local fill = box("Frame", bar, { Size = UDim2.fromScale(1, 1), BackgroundColor3 = Color3.fromRGB(70, 200, 255) })
text("TextLabel", bar, { Size = UDim2.fromScale(1, 1), TextSize = 15, Text = "BOOST", ZIndex = 2 })

---------------------------------------------------------------- buttons on the left
local function sideButton(label, y, color, action)
	local button = box("TextButton", gui, {
		Position = UDim2.new(0, 10, 0.3, y), Size = UDim2.fromOffset(110, 46), BackgroundColor3 = color,
		Font = Enum.Font.FredokaOne, TextSize = 24, TextColor3 = WHITE, Text = label,
	})
	button.Activated:Connect(action)
end

---------------------------------------------------------------- garage
local garage = box("Frame", gui, {
	AnchorPoint = Vector2.new(0.5, 0.5), Position = UDim2.fromScale(0.5, 0.5), Size = UDim2.fromOffset(460, 440), Visible = false, ZIndex = 5,
})
scaled(garage)
text("TextLabel", garage, { Size = UDim2.new(1, 0, 0, 56), TextSize = 32, Text = "GARAGE", TextColor3 = GOLD, ZIndex = 6 })
local close = box("TextButton", garage, {
	AnchorPoint = Vector2.new(1, 0), Position = UDim2.new(1, -8, 0, 8), Size = UDim2.fromOffset(44, 44), BackgroundColor3 = Color3.fromRGB(220, 70, 70),
	Font = Enum.Font.FredokaOne, TextSize = 26, TextColor3 = WHITE, Text = "X", ZIndex = 6,
})
close.Activated:Connect(function()
	garage.Visible = false
end)
local rows = {}
for index, car in Config.CARS do
	local row = box("TextButton", garage, {
		Position = UDim2.new(0, 14, 0, 60 + (index - 1) * 74), Size = UDim2.new(1, -28, 0, 66), Text = "", ZIndex = 6,
	})
	text("TextLabel", row, {
		Position = UDim2.fromOffset(16, 0), Size = UDim2.new(0.5, 0, 1, 0), TextSize = 28, Text = car.name, TextXAlignment = Enum.TextXAlignment.Left, ZIndex = 7,
	})
	local note = text("TextLabel", row, {
		Position = UDim2.fromScale(0.5, 0), Size = UDim2.new(0.5, -16, 1, 0), TextSize = 20, Text = "", TextXAlignment = Enum.TextXAlignment.Right, ZIndex = 7,
	})
	row.Activated:Connect(function()
		if player:GetAttribute("Points") >= car.unlock then
			Remotes.ChooseCar:FireServer(car.name)
			garage.Visible = false
		end
	end)
	rows[index] = { row = row, note = note, car = car }
end

local unlockedBefore
local function refreshGarage()
	local points = player:GetAttribute("Points") or 0
	local unlocked = 0
	for _, entry in rows do
		local open = points >= entry.car.unlock
		local driving = player:GetAttribute("Car") == entry.car.name
		entry.row.BackgroundColor3 = if open then entry.car.color:Lerp(Color3.new(0, 0, 0), 0.25) else Color3.fromRGB(70, 70, 80)
		entry.note.Text = if driving then "DRIVING" elseif open then "TAP TO DRIVE" else `{points} / {entry.car.unlock}`
		if open then
			unlocked += 1
		end
	end
	if unlockedBefore and unlocked > unlockedBefore then
		Hud.banner(rows[unlocked].car.name .. " UNLOCKED!")
	end
	unlockedBefore = unlocked
end

---------------------------------------------------------------- results
local results = box("Frame", gui, {
	AnchorPoint = Vector2.new(0.5, 0.5), Position = UDim2.fromScale(0.5, 0.5), Size = UDim2.fromOffset(420, 330), Visible = false, ZIndex = 3, BackgroundTransparency = 0.1,
})
scaled(results)
text("TextLabel", results, { Size = UDim2.new(1, 0, 0, 60), TextSize = 36, Text = "ROUND OVER!", TextColor3 = GOLD, ZIndex = 4 })
local resultText = text("TextLabel", results, {
	Position = UDim2.fromOffset(20, 64), Size = UDim2.new(1, -40, 1, -76), TextSize = 28, Text = "", TextYAlignment = Enum.TextYAlignment.Top, ZIndex = 4,
})

function Hud.showResults(ranking)
	local lines = {}
	for place = 1, math.min(5, #ranking) do
		table.insert(lines, `{place}. {ranking[place].name} - {ranking[place].score}`)
	end
	resultText.Text = table.concat(lines, "\n\n")
	results.Visible = true
	garage.Visible = false
end

---------------------------------------------------------------- pop-ups
local bannerLabel = text("TextLabel", gui, {
	AnchorPoint = Vector2.new(0.5, 0.5), Position = UDim2.fromScale(0.5, 0.32), Size = UDim2.fromOffset(700, 60), TextSize = 42, Text = "", TextColor3 = GOLD, ZIndex = 8,
})
scaled(bannerLabel)
local bannerCount = 0
function Hud.banner(message: string, seconds: number?)
	bannerCount += 1
	local mine = bannerCount
	bannerLabel.Text = message
	task.delay(seconds or 2.5, function()
		if bannerCount == mine then
			bannerLabel.Text = ""
		end
	end)
end

local comboEnds = 0
function Hud.scored(points: number, multiplier: number, name: string, position: Vector3)
	if multiplier > 1 then
		comboLabel.Text = `COMBO x{multiplier}`
		comboEnds = os.clock() + Config.COMBO_WINDOW
	end
	local anchor = make("Part", workspace, {
		Anchored = true, CanCollide = false, CanQuery = false, CanTouch = false, Transparency = 1, Size = Vector3.one, Position = position + Vector3.new(0, 7, 0),
	})
	local board = make("BillboardGui", anchor, { Size = UDim2.fromOffset(220, 60), AlwaysOnTop = true })
	local label = text("TextLabel", board, {
		Size = UDim2.fromScale(1, 1), TextSize = 26 + multiplier * 3, Text = "+" .. points, TextColor3 = if multiplier > 1 then GOLD else WHITE,
	})
	if name == "GOLDEN GUY" then
		label.Text = "GOLDEN! +" .. points
	end
	local tween = TweenService:Create(anchor, TweenInfo.new(1, Enum.EasingStyle.Quad, Enum.EasingDirection.Out), { Position = anchor.Position + Vector3.new(0, 9, 0) })
	tween.Completed:Once(function()
		anchor:Destroy()
	end)
	tween:Play()
end

-- A big thumb-sized boost button on phones and tablets
function Hud.addBoostButton(setBoost: (boolean) -> ())
	local button = box("TextButton", gui, {
		AnchorPoint = Vector2.new(1, 1), Position = UDim2.new(1, -24, 1, -24), Size = UDim2.fromOffset(110, 110), BackgroundColor3 = Color3.fromRGB(40, 150, 230),
		BackgroundTransparency = 0.2, Font = Enum.Font.FredokaOne, TextSize = 24, TextColor3 = WHITE, Text = "BOOST",
	})
	button.InputBegan:Connect(function(input)
		if input.UserInputType == Enum.UserInputType.Touch or input.UserInputType == Enum.UserInputType.MouseButton1 then
			setBoost(true)
		end
	end)
	button.InputEnded:Connect(function(input)
		if input.UserInputType == Enum.UserInputType.Touch or input.UserInputType == Enum.UserInputType.MouseButton1 then
			setBoost(false)
		end
	end)
end

function Hud.step(driving)
	local stats = player:FindFirstChild("leaderstats")
	local round = stats and stats:FindFirstChild("Round")
	scoreLabel.Text = if round then tostring(round.Value) else "0"
	local left = math.max(0, math.ceil((workspace:GetAttribute("EndsAt") or 0) - workspace:GetServerTimeNow()))
	local playing = workspace:GetAttribute("Phase") == "Play"
	timeLabel.Text = if playing then string.format("%d:%02d", left // 60, left % 60) else `Next: {left}`
	timeLabel.TextColor3 = if playing and left <= 10 then Color3.fromRGB(255, 90, 90) else WHITE
	if os.clock() > comboEnds then
		comboLabel.Text = ""
	end
	speedLabel.Text = `{math.floor(math.abs(driving.speed))} mph`
	fill.Size = UDim2.fromScale(driving.boost, 1)
end

sideButton("Garage", 0, Color3.fromRGB(120, 80, 210), function()
	garage.Visible = not garage.Visible
	refreshGarage()
end)
sideButton("Reset", 54, Color3.fromRGB(80, 90, 110), function()
	Remotes.ResetCar:FireServer()
end)

workspace:GetAttributeChangedSignal("Phase"):Connect(function()
	if workspace:GetAttribute("Phase") == "Play" then
		results.Visible = false
		Hud.banner("GO BONK SOMEBODY!")
	end
end)
player:GetAttributeChangedSignal("Points"):Connect(refreshGarage)
player:GetAttributeChangedSignal("Car"):Connect(refreshGarage)
workspace.CurrentCamera:GetPropertyChangedSignal("ViewportSize"):Connect(resize)
resize()

return Hud
