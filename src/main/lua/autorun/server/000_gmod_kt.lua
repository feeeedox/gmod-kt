local PREFIX = "[gmod-kt]"

local function logError(msg)
    ErrorNoHalt(("%s %s\n"):format(PREFIX, msg))
end

local ok, err = pcall(require, "kotlin")
local core = kotlin
if not ok or type(core) ~= "table" or type(core.restore) ~= "function" then
    logError(("Could not initialize core: %s"):format(tostring(err)))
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