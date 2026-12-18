import { StateManager, createStateProxy } from '../../../shared/state/StateManager.js';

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
    recycle: 0,
    aion: 0,
    maxauto: 0,
    impulseauto: 0, // TODO: for future implementation of AC automated control, should replace maxauto
    targetTemp: '--',
    outside_temp: '--',
    inside_temp: '--',

    // Regen screen states
    regenMode: 'Normal',
    lastRegenValue: 0,
    onepedal: false,
    // HEV energy reserve (power_reserve_config): '1' Inteligente, '2' Prioritário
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
    carPlayInDash: false,
    projectionMirrorInDash: false,
    aaClusterInDash: false,
    carPlayClusterInDash: false,
    projectionPreparingD3: false,
    projectionCardOverlayAllowed: false,
    clusterEnabled: true,
    // Whether a wallpaper is actually painted behind the cluster webview.
    // Defaults to false so a boot frame (or an app build that never pushes it)
    // keeps the no-app masks full size instead of exposing the native dash.
    clusterBackground: false,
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
    bsdLeft: false,
    bsdRight: false,
    tripAnalysisActive: false,
    tripAnalysisScore: null,
});

var getState = function (key) { return stateManager.get(key); };
var setState = function (key, value) { stateManager.set(key, value); };
var subscribe = function (key, callback) { return stateManager.subscribe(key, callback); };

var state = createStateProxy(stateManager);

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
