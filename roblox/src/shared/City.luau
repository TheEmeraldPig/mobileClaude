-- The city plan: which block goes where, and the paths people walk on.
-- Data only; CityBuilder turns it into parts.
local City = {}

City.GRID = 5
City.PITCH = 120 -- distance between block centres
City.ROAD = 36
City.BLOCK = City.PITCH - City.ROAD
City.HALF = City.GRID * City.PITCH / 2 + City.ROAD / 2 -- centre to outer wall
City.PATH = 35 -- block centre to the middle of its sidewalk
City.BUILDING = 56 -- buildings stay inside this square, clear of the sidewalk

-- B = buildings, P = park, R = plaza with ramps
local PLAN = {
	"BBPBB",
	"BRBBP",
	"BBRBB",
	"PBBRB",
	"BBPBB",
}

function City.kind(i: number, j: number): string
	return string.sub(PLAN[j], i, i)
end

function City.center(i: number, j: number): Vector3
	local mid = (City.GRID + 1) / 2
	return Vector3.new((i - mid) * City.PITCH, 0, (j - mid) * City.PITCH)
end

-- Road crossings inside the city, used as car spawns
function City.crossings(): { Vector3 }
	local list = {}
	for i = 1, City.GRID - 1 do
		for j = 1, City.GRID - 1 do
			table.insert(list, City.center(i, j) + Vector3.new(City.PITCH / 2, 0, City.PITCH / 2))
		end
	end
	return list
end

-- Walking graph: nodes[n] = { pos = Vector3, links = { n, ... } }
function City.graph()
	local nodes = {}
	local corner = {}
	local function link(a, b)
		table.insert(nodes[a].links, b)
		table.insert(nodes[b].links, a)
	end
	local offsets = {
		Vector3.new(-City.PATH, 0, -City.PATH),
		Vector3.new(City.PATH, 0, -City.PATH),
		Vector3.new(City.PATH, 0, City.PATH),
		Vector3.new(-City.PATH, 0, City.PATH),
	}
	for i = 1, City.GRID do
		corner[i] = {}
		for j = 1, City.GRID do
			local ids = {}
			for c, offset in offsets do
				table.insert(nodes, { pos = City.center(i, j) + offset, links = {} })
				ids[c] = #nodes
			end
			for c = 1, 4 do
				link(ids[c], ids[c % 4 + 1])
			end
			if City.kind(i, j) ~= "B" then
				table.insert(nodes, { pos = City.center(i, j), links = {} })
				for c = 1, 4 do
					link(ids[c], #nodes)
				end
			end
			corner[i][j] = ids
		end
	end
	-- Crossing the road to the next block
	for i = 1, City.GRID do
		for j = 1, City.GRID do
			local here = corner[i][j]
			if i < City.GRID then
				link(here[2], corner[i + 1][j][1])
				link(here[3], corner[i + 1][j][4])
			end
			if j < City.GRID then
				link(here[4], corner[i][j + 1][1])
				link(here[3], corner[i][j + 1][2])
			end
		end
	end
	return nodes
end

return City
