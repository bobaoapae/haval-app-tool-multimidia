function StateManager(initialState) {
    this._state = {};
    for (var key in initialState) {
        if (initialState.hasOwnProperty(key)) {
            this._state[key] = initialState[key];
        }
    }
    this._listeners = new Map();
}

StateManager.prototype.get = function (key) {
    return this._state[key];
};

StateManager.prototype.set = function (key, value) {
    // Raw-CAN-value -> label translation (espStatus, evMode, drivingMode, ...)
    // happens upstream in window.control via the shared carConstants helper,
    // so no per-key special-casing is needed here.
    if (this._state[key] !== value) {
        this._state[key] = value;
        this._notifyListeners(key, value);
    }
};

StateManager.prototype.getState = function () {
    var newState = {};
    for (var key in this._state) {
        if (this._state.hasOwnProperty(key)) {
            newState[key] = this._state[key];
        }
    }
    return newState;
};

StateManager.prototype.subscribe = function (key, callback) {
    if (!this._listeners.has(key)) {
        this._listeners.set(key, new Set());
    }
    this._listeners.get(key).add(callback);

    // Return unsubscribe function
    var self = this;
    return function () {
        var listeners = self._listeners.get(key);
        if (listeners) {
            listeners.delete(callback);
        }
    };
};

StateManager.prototype._notifyListeners = function (key, value) {
    var listeners = this._listeners.get(key);
    if (listeners) {
        listeners.forEach(function (callback) {
            try {
                callback(value, key);
            } catch (error) {
                console.error('Error in state listener:', error);
            }
        });
    }
};

var stateManager = new StateManager({
    // Main Menu state
    screen: 'main_menu',
    cardId: 1,
    tempUnit: '°C',
    focusedMenuItem: 'option_7',
    espStatus: 'ON',
    drivingMode: 'Normal',
    steerMode: 'Conforto',
    evMode: 'HEV',

    // Ac screen states
    focusArea: 'fan',
    temp: '--',
    fan: '-',
    power: 0,
    auto: 0,
    // Raw car.hvac.cycle_mode: 1 is fresh air, 0 is recirculating (see aircon/cycleMode.js).
    // Seeded to fresh air so the boot frame before the car's first push reads as OFF.
    recycle: 1,
    aion: 0,
    maxauto: 0,
    impulseauto: 0, // TODO: for future implementation of AC automated control, should replace maxauto
    targetTemp: '--',
    outside_temp: '--',
    inside_temp: '--',

    // Derived hybrid power flow, published by the native PowerFlowTracker as
    // `haval.power.flow` (v1|state|ice|front|rear) and unpacked in
    // shared/car/carDerivations.js. front/rear: 0 off, 1 drive, -1 regen.
    powerState: 'idle',
    powerIce: false,
    powerFront: 0,
    powerRear: 0,

    // Regen / HEV reserve states
    regenMode: 'Normal',
    lastRegenValue: 0,
    onepedal: false,
    // Saved energy_recovery_level CAN value to restore when leaving One-Pedal.
    regenBeforeOnePedal: '0',
    // HEV energy reserve: '1' Inteligente, '2' Prioritário; SOC target 20–80.
    hevReserve: '1',
    hevSocTarget: 50,

    // Graph values
    currentGraph: 'evConsumption',
    evPowerFactor: 0,
    evPowerKw: 0,
    instantEVConsumption: 0,
    gasConsumption: 0.0,
    gasConsumptionMetric: 'Km/l',
    gasConsumptionIdle: 0.0,
    gasConsumptionMetricIdle: 'L/hora',
    gasConsumptionMode: 'Running',
    carSpeed: 0,
    engineRPM: 0,
    evPowerKwAvg: 0,

    // Template states
    display: 'Normal', //Display mode, should be either Normal, Esportivo, Reduzido or Clean
    displayFocus: 'sel_template',
    appInDash: false,
    clusterEnabled: true,
    brightness: 100,
    fuelRange: 0,
    fuelPercent: 0,
    fuelTankLiters: 60,
    fuelDisplayUnit: 'liters',
    batteryRange: 0,
    batteryPercent: 0,
    clockTime: '--:--',
    gearState: 'P',
    evModeLabel: 'NORMAL',

    // Revision Info / Odometer
    odometer: 0,
    nextRevisionKm: 0,
    nextRevisionDate: 0,
    enableRevisionWarning: false,
    enableOdometer: false,
    warningActive: false,
    // 'warn' (red WARN) or 'info' (white INFO, e.g. fuel door ready). Host-owned, additive.
    warningKind: 'warn',
    warningDismissed: false,
    bsdLeft: false,
    bsdRight: false,
    tripAnalysisActive: false,
    tripAnalysisScore: null,
    menuFocusArea: 'main',
    focusedAjustesItem: 'ajuste_driving',

    // "Câmera" menu (components/camera). clusterCameraState is pushed by the host.
    cameraSource: 'avm360',
    cameraPosition: 'direita',
    cameraOverMap: 'nao',
    cameraShow: 'menu',
    cameraDirections: 'ocultar',
    cameraNight: 'sim',
    cameraConfigPage: 'main',
    cameraConfigFocus: 'camera_source',
    clusterCameraState: 'off',
});

var getState = function (key) { return stateManager.get(key); };
var setState = function (key, value) { stateManager.set(key, value); };
var subscribe = function (key, callback) { return stateManager.subscribe(key, callback); };

var state = new Proxy({}, {
    get: function (target, prop) {
        return stateManager.get(prop);
    },
    set: function (target, prop, value) {
        stateManager.set(prop, value);
        return true;
    }
});

let instantEVEMA = 0;
const EMA_ALPHA = 0.3;

const updateInstantConsumption = () => {
    const power = getState('evPowerKw') || 0;
    const speed = parseFloat(getState('carSpeed')) || 0;

    let consumption = 0;
    const speedThreshold = 10;

    if (speed <= 0) {
        consumption = 0;
        instantEVEMA = 0; // Force immediate 0 to avoid trailing values
    } else {
        const physicalValue = (power * 100) / speed;

        if (speed < speedThreshold) {
            // Smooth blending: w = x^3 * (4 - 3x) where x = speed / threshold
            // This ensures O(s^3) fade at 0 and zero-derivative match at threshold.
            const x = speed / speedThreshold;
            const weight = Math.pow(x, 3) * (4 - 3 * x);
            consumption = physicalValue * weight;
        } else {
            consumption = physicalValue;
        }
    }

    // Noise reduction (EMA)
    instantEVEMA = (instantEVEMA * (1 - EMA_ALPHA)) + (consumption * EMA_ALPHA);

    setState('instantEVConsumption', instantEVEMA);
};

subscribe('evPowerKw', updateInstantConsumption);
subscribe('carSpeed', updateInstantConsumption);

// Synchronize driving mode with top bar label
subscribe('drivingMode', (val) => {
    setState('evModeLabel', String(val).toUpperCase());
});

export { stateManager, getState, setState, subscribe, state };
