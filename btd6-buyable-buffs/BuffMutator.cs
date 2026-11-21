using System;
using System.Collections.Generic;
using System.Linq;
using BTD_Mod_Helper.Api.Towers;
using Il2CppAssets.Scripts.Models;
using Il2CppAssets.Scripts.Simulation.Objects;
using Il2CppAssets.Scripts.Simulation.Towers;
using Newtonsoft.Json.Linq;

namespace BuyableBuffs;

/// <summary>
/// A bought buff on a tower. Like Geraldo's items, brews and Village auras, it's a mutator on the tower itself:
/// it shows the buff's icon, is re-applied whenever the tower's model is rebuilt (upgrades), never runs out and is
/// saved with the game. A tower can have several of them, one per chain; the data says which item and how many
/// stacks.
/// </summary>
public class BuffMutator : ModMutator
{
    public override bool IsUnique => false;

    public override bool Saved => true;

    public static JObject Data(BuffItem item, int stacks) => new() { ["k"] = item.Key, ["s"] = stacks };

    public static (BuffItem? item, int stacks) Read(JToken? data)
    {
        try
        {
            if (data is not JObject o) return (null, 0);
            return (Buffs.Get(o.Value<string>("k") ?? ""), Math.Max(1, o.Value<int?>("s") ?? 1));
        }
        catch
        {
            return (null, 0);
        }
    }

    public override BehaviorMutator Create(JToken? data = null)
    {
        var mutator = base.Create(data);
        var (item, _) = Read(data);
        if (item != null && Icons.Indicator(item) is { } indicator) R.Set(mutator, "buffIndicator", indicator);
        return mutator;
    }

    public override bool Mutate(Model baseModel, Model model, JToken data)
    {
        if (R.TypeName(model) != "TowerModel") return false;
        var (item, stacks) = Read(data);
        if (item == null) return false;
        for (var i = 0; i < stacks; i++)
        foreach (var fx in item.Effects)
        {
            try
            {
                fx.Apply(model);
            }
            catch
            {
                // one effect failing shouldn't remove the others
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ reading/writing a tower's buffs

    /// <summary>Every bought buff on a tower: item -> stacks.</summary>
    public static Dictionary<BuffItem, int> On(Tower tower)
    {
        var result = new Dictionary<BuffItem, int>();
        var id = BTD_Mod_Helper.Api.ModContent.GetInstance<BuffMutator>().MutatorId;
        foreach (var timed in R.Items(R.Get(tower, "mutators")))
        {
            var mutator = R.Get(timed, "mutator");
            if (R.Str(mutator, "id") != id) continue;
            JToken? data = null;
            try
            {
                data = JToken.Parse(R.Str(mutator, "bloonTag"));
            }
            catch
            {
                // not ours
            }
            var (item, stacks) = Read(data);
            if (item != null) result[item] = stacks;
        }
        return result;
    }

    /// <summary>Replaces all of a tower's bought buffs with these.</summary>
    public static void Set(Tower tower, Dictionary<BuffItem, int> buffs)
    {
        var instance = BTD_Mod_Helper.Api.ModContent.GetInstance<BuffMutator>();
        R.Call(tower, "RemoveMutatorsById", instance.MutatorId);
        foreach (var (item, stacks) in buffs)
        {
            R2.CallNamed(tower, "AddMutator", instance.Create(Data(item, stacks)), new Dictionary<string, object?>
            {
                ["time"] = -1,
                ["roundsRemaining"] = -1,
                ["updateDuration"] = true,
                ["applyMutation"] = true,
                ["useRoundTime"] = true,
                ["includeSubTowers"] = true,
            });
        }
    }
}
