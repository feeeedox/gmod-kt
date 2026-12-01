local PREFIX = "[gmod-kt]"

local function logError(msg)
    ErrorNoHalt(("%s %s\n"):format(PREFIX, msg))
end

local ok, err = pcall(require, "kotlin")

if not ok then
    logError(("Could not load core: %s"):format(tostring(err)))
    return
end

local core = _G.kotlin

if type(core) ~= "table" then
    logError(("Expected global kotlin table, got %s"):format(type(core)))
    return
end

if type(core.restore) ~= "function" then
    logError(("Expected kotlin.restore function, got %s"):format(type(core.restore)))
    PrintTable(core)
    return
end

local HOOKS = {
    "Initialize",
    "InitPostEntity",
}

local function cleanupHooks()
    for _, eventName in ipairs(HOOKS) do
        hook.Remove(eventName, "gmod-kt.restore")
    end
end

local function restoreModules()
    cleanupHooks()

    local loaded, failed = core.restore()
    if type(loaded) ~= "number" then
        logError(("Restore failed: %s"):format(tostring(failed)))
        return
    end

    print(("%s Restored %d module(s), %d failed"):format(PREFIX, loaded, failed or 0))
end

for _, eventName in ipairs(HOOKS) do
    hook.Add(eventName, "gmod-kt.restore", restoreModules)
end