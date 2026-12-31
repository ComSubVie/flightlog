<template>
  <Teleport to="body">
    <div v-if="open" class="modal-backdrop" @click.self="$emit('close')">
      <section class="modal-panel" role="dialog" aria-modal="true" :aria-labelledby="`editor-title-${kind}`" @keydown.esc="onEditorEscape">
        <header class="modal-header">
          <div><p class="eyebrow">NEW {{ resourceLabels[kind].singular.toUpperCase() }} / ENTRY</p>
            <h2 :id="`editor-title-${kind}`">{{ createHeading }}</h2></div>
          <button class="icon-button modal-close" type="button" aria-label="Close form" @click="$emit('close')"><X :size="19" /></button>
        </header>

      <form class="modal-body" novalidate @submit.prevent="submit">
        <div class="form-grid">
          <template v-if="kind === 'pilots'">
            <FormField label="Pilot name" field-id="pilot-name" :error="fieldErrors.name" required class="form-field-full">
              <input id="pilot-name" v-model.trim="form.name" class="form-control" required maxlength="120" />
            </FormField>
            <FormField label="Registration" field-id="pilot-registration" hint="Optional unique club registration.">
              <input id="pilot-registration" v-model.trim="form.registration" class="form-control" maxlength="40" />
            </FormField>
            <FormField label="Description" field-id="pilot-description" class="form-field-full">
              <textarea id="pilot-description" v-model.trim="form.description" class="form-control" maxlength="2000" />
            </FormField>
            <ModelImageField v-model="imageFile" input-id="pilot-image"
              hint="Optional JPEG or PNG up to 5 MiB. Without an image, the pilot placeholder is shown."
              placeholder-alt="Pilot placeholder image" />
          </template>

          <template v-else-if="kind === 'models'">
            <FormField label="Assigned pilot" field-id="model-pilot" :error="fieldErrors.pilotId" required class="form-field-full">
              <select id="model-pilot" v-model.number="form.pilotId" class="form-control" required :disabled="optionsLoading || Boolean(optionsError) || duplicatePilotNames">
                <option value="" disabled>Select pilot</option><option v-for="pilot in pilots" :key="pilot.id" :value="pilot.id">{{ pilot.name }}</option>
              </select>
            </FormField>
            <FormField label="Model name" field-id="model-name" :error="fieldErrors.name" required>
              <input id="model-name" v-model.trim="form.name" class="form-control" required maxlength="120" />
            </FormField>
            <FormField label="Build date" field-id="model-build-date">
              <input id="model-build-date" v-model="form.buildDate" class="form-control" type="date" />
            </FormField>
            <FormField label="Type" field-id="model-type" :error="fieldErrors.type" required>
              <select id="model-type" v-model="form.type" class="form-control" required>
                <option value="" disabled>Select type</option>
                <option v-for="type in modelTypes" :key="type" :value="type">{{ humanize(type) }}</option>
              </select>
            </FormField>
            <FormField label="Status" field-id="model-status" required class="form-field-full">
              <select id="model-status" v-model="form.status" class="form-control" required>
                <option v-for="status in modelStatuses" :key="status" :value="status">{{ humanize(status) }}</option>
              </select>
            </FormField>
            <FormField :label="modelSizeLabel(form.type, { includeUnit: true })" field-id="model-wingspan" :error="fieldErrors.wingspanMm">
              <input id="model-wingspan" v-model.number="form.wingspanMm" class="form-control" type="number" min="1" max="2147483647" step="1" />
            </FormField>
            <FormField label="Length (mm)" field-id="model-length" :error="fieldErrors.lengthMm">
              <input id="model-length" v-model.number="form.lengthMm" class="form-control" type="number" min="1" max="2147483647" step="1" />
            </FormField>
            <FormField label="Empty weight (g)" field-id="model-weight" :error="fieldErrors.weightGrams"
              hint="Empty weight must be greater than zero, excludes the battery, and uses an empty fuel tank for IC engines.">
              <input id="model-weight" v-model.number="form.emptyWeightGrams" class="form-control" type="number" min="0" step="any" />
            </FormField>
            <FormField label="Manufacturer" field-id="model-manufacturer" :error="fieldErrors.manufacturer">
              <input id="model-manufacturer" v-model.trim="form.modelManufacturer" class="form-control" maxlength="120" />
            </FormField>
            <FormField label="Source URL" field-id="model-source-url" :error="fieldErrors.sourceUrl">
              <input id="model-source-url" v-model.trim="form.modelSourceUrl" class="form-control" type="url" maxlength="2048" />
            </FormField>
            <FormField label="Notes" field-id="model-notes" :error="fieldErrors.notes" class="form-field-full">
              <textarea id="model-notes" v-model.trim="form.modelNotes" class="form-control" maxlength="2000" />
            </FormField>
            <fieldset class="form-field form-field-full guide-fields">
              <legend class="field-label">Optional battery compatibility guide</legend>
              <p class="field-hint">Inclusive bounds for the complete combination. Leave any bound blank for no limit.</p>
              <FormField label="Minimum cells" field-id="model-guide-min-cells" :error="fieldErrors['batteryCompatibility.minCells']"><input id="model-guide-min-cells" v-model="form.minCells" class="form-control" type="number" min="1" step="1" /></FormField>
              <FormField label="Maximum cells" field-id="model-guide-max-cells" :error="fieldErrors['batteryCompatibility.maxCells']"><input id="model-guide-max-cells" v-model="form.maxCells" class="form-control" type="number" min="1" step="1" /></FormField>
              <FormField label="Minimum capacity (mAh)" field-id="model-guide-min-capacity" :error="fieldErrors['batteryCompatibility.minCapacity']"><input id="model-guide-min-capacity" v-model="form.minCapacity" class="form-control" type="number" min="0.01" step="any" /></FormField>
              <FormField label="Maximum capacity (mAh)" field-id="model-guide-max-capacity" :error="fieldErrors['batteryCompatibility.maxCapacity']"><input id="model-guide-max-capacity" v-model="form.maxCapacity" class="form-control" type="number" min="0.01" step="any" /></FormField>
              <FormField label="Minimum combined weight (g)" field-id="model-guide-min-weight" :error="fieldErrors['batteryCompatibility.minWeightGrams']"><input id="model-guide-min-weight" v-model="form.minWeightGrams" class="form-control" type="number" min="0" step="any" /></FormField>
              <FormField label="Maximum combined weight (g)" field-id="model-guide-max-weight" :error="fieldErrors['batteryCompatibility.maxWeightGrams']"><input id="model-guide-max-weight" v-model="form.maxWeightGrams" class="form-control" type="number" min="0" step="any" /></FormField>
            </fieldset>
            <ModelImageField v-model="imageFile" input-id="model-image" />
          </template>

          <template v-else-if="kind === 'airfields'">
            <FormField label="Airfield name" field-id="airfield-name" :error="fieldErrors.name" required class="form-field-full">
              <input id="airfield-name" v-model.trim="form.name" class="form-control" required maxlength="120" />
            </FormField>
            <FormField label="Owner pilot profile" field-id="airfield-owner" :error="fieldErrors.ownerPilotId"
              :required="auth.hasRole('PILOT')">
              <select id="airfield-owner" v-model="form.ownerPilotId" class="form-control"
                :required="auth.hasRole('PILOT')" :disabled="optionsLoading || Boolean(optionsError)">
                <option :value="null" :disabled="auth.hasRole('PILOT')">
                  {{ auth.hasRole('PILOT') ? 'Select a managed pilot profile' : 'No pilot owner (ADMIN only)' }}
                </option>
                <option v-for="pilot in availableAirfieldOwners" :key="pilot.id" :value="pilot.id">
                  {{ pilot.name }} · profile {{ pilot.id }}
                </option>
              </select>
            </FormField>
            <FormField label="Visibility" field-id="airfield-visibility" required>
              <select id="airfield-visibility" v-model="form.visibility" class="form-control" required>
                <option value="PRIVATE">Private</option>
                <option value="PUBLIC">Public to signed-in users</option>
              </select>
            </FormField>
            <FormField label="Latitude" field-id="airfield-latitude" :error="fieldErrors.latitude" required>
              <input id="airfield-latitude" v-model.number="form.latitude" class="form-control" type="number" min="-90" max="90" step="any" required />
            </FormField>
            <FormField label="Longitude" field-id="airfield-longitude" :error="fieldErrors.longitude" required>
              <input id="airfield-longitude" v-model.number="form.longitude" class="form-control" type="number" min="-180" max="180" step="any" required />
            </FormField>
            <FormField label="Elevation (metres above sea level)" field-id="airfield-elevation"
              :error="fieldErrors.elevationMeters" hint="Optional; enter a negative value for below sea level.">
              <input id="airfield-elevation" v-model="form.elevationMeters" class="form-control" type="number"
                min="-100000" max="100000" step="any" />
            </FormField>
            <fieldset class="form-field form-field-full">
              <legend class="field-label">Flying types</legend>
              <div class="airfield-type-options">
                <label v-for="type in airfieldTypes" :key="type" class="toggle-field">
                  <input v-model="form.types" type="checkbox" :value="type" />
                  {{ humanize(type) }}
                </label>
              </div>
            </fieldset>
            <FormField label="Website URL" field-id="airfield-website" :error="fieldErrors.websiteUrl"
              hint="Optional absolute HTTP(S) URL.">
              <input id="airfield-website" v-model="form.websiteUrl" class="form-control" type="url" maxlength="2048" />
            </FormField>
            <FormField label="MADB ID" field-id="airfield-madb" :error="fieldErrors.madbId"
              hint="Manually entered identifier; FlightLog does not retrieve MADB data.">
              <input id="airfield-madb" v-model="form.madbId" class="form-control" maxlength="200" />
            </FormField>
            <div class="form-field form-field-full">
              <button ref="pickerInvoker" class="button button-secondary" type="button" @click="openPicker">
                Choose coordinates on map
              </button>
              <p class="field-hint">The map is optional; the numeric coordinate fields remain available.</p>
            </div>
            <p v-if="manualAirfieldCoverageNotice" class="map-coverage-message form-field-full" role="note">
              This latitude is outside Web Mercator imagery coverage. The numeric coordinates remain valid and can be saved; map imagery will not move or clamp this location.
            </p>
          </template>

          <template v-else-if="kind === 'batteries'">
            <FormField label="Assigned pilot" field-id="battery-pilot" :error="fieldErrors.pilotId" required class="form-field-full">
              <select id="battery-pilot" v-model.number="form.pilotId" class="form-control" required :disabled="optionsLoading || Boolean(optionsError) || duplicatePilotNames">
                <option value="" disabled>Select pilot</option><option v-for="pilot in pilots" :key="pilot.id" :value="pilot.id">{{ pilot.name }}</option>
              </select>
            </FormField>
            <FormField label="Battery name" field-id="battery-name" :error="fieldErrors.name" required>
              <input id="battery-name" v-model.trim="form.name" class="form-control" required maxlength="120" />
            </FormField>
            <FormField label="Cells" field-id="battery-cells" :error="fieldErrors.cellCount" required>
              <input id="battery-cells" v-model.number="form.cellCount" class="form-control" type="number" min="1" step="1" required />
            </FormField>
            <FormField label="Capacity (mAh)" field-id="battery-capacity" :error="fieldErrors.capacity" required>
              <input id="battery-capacity" v-model.number="form.capacity" class="form-control" type="number" min="0.01" step="any" required />
            </FormField>
            <FormField label="Manufacturer" field-id="battery-manufacturer"><input id="battery-manufacturer" v-model.trim="form.manufacturer" class="form-control" /></FormField>
            <FormField label="Battery type" field-id="battery-type"><input id="battery-type" v-model.trim="form.batteryType" class="form-control" /></FormField>
            <FormField label="Continuous discharge (C)" field-id="battery-c-rating" :error="fieldErrors.cRating">
              <input id="battery-c-rating" v-model="form.cRating" class="form-control" type="number" min="0.01" step="any" />
            </FormField>
            <FormField label="Charge (C)" field-id="battery-charge-rating"><input id="battery-charge-rating" v-model="form.chargeCRating" class="form-control" type="number" min="0.01" step="any" /></FormField>
            <FormField label="Maximum discharge (C)" field-id="battery-max-rating"><input id="battery-max-rating" v-model="form.maxDischargeCRating" class="form-control" type="number" min="0.01" step="any" /></FormField>
            <FormField label="Lifetime cycles" field-id="battery-cycles" hint="Include known earlier charges. Blank means unknown."><input id="battery-cycles" v-model="form.cycles" class="form-control" type="number" min="0" max="2147483647" step="1" /></FormField>
            <FormField label="Purchase date" field-id="battery-date" :error="fieldErrors.purchaseDate" class="form-field-full">
              <input id="battery-date" v-model="form.purchaseDate" class="form-control" type="date" />
            </FormField>
            <FormField label="Weight (grams)" field-id="battery-weight" hint="Optional. Leave blank when the weight is unknown." :error="fieldErrors.weightGrams">
              <input id="battery-weight" v-model="form.weightGrams" class="form-control" type="number" min="0" step="any" />
            </FormField>
          </template>

          <template v-else>
            <FormField label="Pilot" field-id="flight-pilot" :error="fieldErrors.pilotId" required>
              <select id="flight-pilot" v-model.number="form.pilotId" class="form-control" required :disabled="optionsLoading || Boolean(optionsError) || duplicatePilotNames" @change="handleFlightPilotChange">
                <option :value="0" disabled>Select pilot</option><option v-for="pilot in pilots" :key="pilot.id" :value="pilot.id">{{ pilot.name }}</option>
              </select>
            </FormField>
            <FormField label="Model" field-id="flight-model" :error="fieldErrors.modelId" required>
              <select id="flight-model" v-model.number="form.modelId" class="form-control" required
                :disabled="optionsLoading || modelsLoading || Boolean(optionsError) || Boolean(modelOptionsError) || !form.pilotId || modelNameAmbiguous">
                <option :value="0" disabled>Select model</option>
                <option v-for="model in availableModels" :key="model.id" :value="model.id">{{ model.name }} · {{ humanize(model.status ?? '') }}</option>
              </select>
            </FormField>
            <FormField label="Airfield" field-id="flight-airfield" :error="fieldErrors.airfieldId" required>
              <select id="flight-airfield" v-model.number="form.airfieldId" class="form-control" required
                :disabled="optionsLoading || modelsLoading || Boolean(optionsError) || Boolean(modelOptionsError) || Boolean(airfieldOptionsError) || !form.pilotId">
                <option :value="0" disabled>Select airfield</option><option v-for="airfield in airfields" :key="airfield.id" :value="airfield.id">{{ airfield.name }}</option>
              </select>
            </FormField>
            <FormField label="Batteries" field-id="flight-batteries" :error="fieldErrors.batteryIds">
              <select id="flight-batteries" v-model="form.batteryIds" class="form-control multi-select" multiple :disabled="optionsLoading || Boolean(optionsError)">
                <option v-for="battery in visibleBatteries" :key="battery.id" :value="String(battery.id)">
                  {{ battery.name }} · {{ battery.cellCount }} cells · {{ battery.capacity }} mAh ·
                  {{ battery.weightGrams == null ? 'weight unknown' : `${battery.weightGrams} g` }}
                  {{ isBatteryIncompatible(battery) ? ' · incompatible with current selection' : '' }}
                </option>
              </select>
              <small class="field-hint">Battery selection is optional. Logging a flight does not increase cycles.</small>
            </FormField>
            <FormField label="Battery connection mode" field-id="flight-connection-mode">
              <select id="flight-connection-mode" v-model="form.batteryConnectionMode" class="form-control"
                :disabled="form.batteryIds.length < 2">
                <option value="">Not specified</option>
                <option value="SERIES">Series</option>
                <option value="PARALLEL">Parallel</option>
              </select>
              <small v-if="form.batteryIds.length >= 2 && !form.batteryConnectionMode" class="field-hint">Choose a mode before saving two or more batteries.</small>
            </FormField>
            <div class="form-field form-field-full combination-summary" role="status" aria-live="polite">
              <strong>Combination: {{ combinationResult.status.toLowerCase() }}</strong>
              <span>{{ combinationSummary }}</span>
              <span v-for="reason in combinationResult.reasons" :key="reason">{{ reason }}</span>
            </div>
            <div class="form-field form-field-full">
              <label class="toggle-field"><input id="flight-show-all" v-model="form.showAllBatteries" type="checkbox" /> Show all batteries, including incompatible combinations</label>
              <p v-if="submissionBlocked && finalCombinationResult.status === 'INCOMPATIBLE'" class="field-hint">Adjust the selection or enable Show all to save this incompatible combination.</p>
              <p v-if="showAllWarning" class="form-error" role="status">This combination conflicts with a model guide or parallel cell-count requirement. It can still be saved because Show all is enabled.</p>
            </div>
            <FormField label="Takeoff" field-id="flight-takeoff" :error="fieldErrors.takeoffAt" required>
              <input id="flight-takeoff" v-model="form.takeoffAt" class="form-control" type="datetime-local" required />
            </FormField>
            <FormField label="Duration (seconds)" field-id="flight-duration" :error="fieldErrors.durationSeconds" required>
              <input id="flight-duration" v-model.number="form.durationSeconds" class="form-control" type="number" min="1" step="1" required />
            </FormField>
            <FormField label="Takeoffs and landings" field-id="flight-takeoff-landing-count"
              :error="fieldErrors.takeoffLandingCount" required>
              <input id="flight-takeoff-landing-count" v-model.number="form.takeoffLandingCount" class="form-control"
                type="number" min="1" max="2147483647" step="1" required />
            </FormField>
            <FormField label="Incident / event" field-id="flight-event" class="form-field-full">
              <textarea id="flight-event" v-model.trim="form.event" class="form-control" maxlength="2000" />
            </FormField>
            <FormField label="Purpose" field-id="flight-purpose" :error="fieldErrors.purpose">
              <select id="flight-purpose" v-model="form.purpose" class="form-control">
                <option value="">Not recorded</option>
                <option value="TRAINING">Training</option>
                <option value="COMPETITION">Competition</option>
                <option value="TEST">Test</option>
                <option value="OTHER">Other</option>
              </select>
            </FormField>
            <FormField label="Weather" field-id="flight-weather" :error="fieldErrors.weather">
              <input id="flight-weather" v-model="form.weather" class="form-control" maxlength="200" />
            </FormField>
            <FormField label="Temperature (°C)" field-id="flight-temperature" :error="fieldErrors.temperatureCelsius">
              <input id="flight-temperature" v-model="form.temperatureCelsius" class="form-control" type="number"
                min="-100" max="100" step="any" />
            </FormField>
            <FormField label="Wind speed (km/h)" field-id="flight-wind-speed" :error="fieldErrors.windSpeedKmh">
              <input id="flight-wind-speed" v-model="form.windSpeedKmh" class="form-control" type="number"
                min="0" step="any" />
            </FormField>
            <FormField label="Wind gust (km/h)" field-id="flight-wind-gust" :error="fieldErrors.windGustKmh">
              <input id="flight-wind-gust" v-model="form.windGustKmh" class="form-control" type="number"
                min="0" step="any" />
            </FormField>
            <FormField label="Wind direction (°)" field-id="flight-wind-direction"
              :error="fieldErrors.windDirectionDegrees">
              <input id="flight-wind-direction" v-model="form.windDirectionDegrees" class="form-control"
                type="number" min="0" max="359" step="1" />
            </FormField>
            <FormField label="Air pressure (hPa)" field-id="flight-air-pressure"
              :error="fieldErrors.airPressureHpa">
              <input id="flight-air-pressure" v-model="form.airPressureHpa" class="form-control"
                type="number" min="0" max="1500" step="any" />
            </FormField>
            <FormField label="Humidity (%)" field-id="flight-humidity" :error="fieldErrors.humidityPercent">
              <input id="flight-humidity" v-model="form.humidityPercent" class="form-control"
                type="number" min="0" max="100" step="any" />
            </FormField>
            <FormField label="Sun duration (seconds)" field-id="flight-sun-duration"
              :error="fieldErrors.sunDurationSeconds">
              <input id="flight-sun-duration" v-model="form.sunDurationSeconds" class="form-control"
                type="number" min="0" max="600" step="1" />
            </FormField>
            <FormField label="Weather category" field-id="flight-weather-category"
              :error="fieldErrors.weatherCategory">
              <select id="flight-weather-category" v-model="form.weatherCategory" class="form-control">
                <option value="">Not recorded</option>
                <option value="SUNNY">Sunny</option>
                <option value="CLOUDY">Cloudy</option>
                <option value="VERY_CLOUDY">Very cloudy</option>
                <option value="FOG">Fog</option>
              </select>
            </FormField>
            <div v-if="auth.hasRole('ADMIN', 'PILOT')" class="form-field form-field-full weather-suggestion">
              <button ref="weatherSuggestionButton" class="button button-secondary" type="button"
                :disabled="weatherSuggestionPending" :aria-busy="weatherSuggestionPending"
                @click="requestWeatherSuggestion">Use weather suggestion</button>
              <p v-if="weatherSuggestionMessage" class="field-hint" role="status">{{ weatherSuggestionMessage }}</p>
              <p v-if="weatherSuggestionAlert" class="form-error" role="alert">{{ weatherSuggestionAlert }}</p>
            </div>
            <FormField label="Energy used (Wh)" field-id="flight-energy-used" :error="fieldErrors.energyUsedWh">
              <input id="flight-energy-used" v-model="form.energyUsedWh" class="form-control" type="number"
                min="0" step="any" />
            </FormField>
            <FormField label="Fuel used (ml)" field-id="flight-fuel-used" :error="fieldErrors.fuelUsedMl">
              <input id="flight-fuel-used" v-model="form.fuelUsedMl" class="form-control" type="number"
                min="0" step="any" />
            </FormField>
            <FormField label="Motor run time (seconds)" field-id="flight-motor-run-time"
              :error="fieldErrors.motorRunTimeSeconds">
              <input id="flight-motor-run-time" v-model="form.motorRunTimeSeconds" class="form-control"
                type="number" min="1" max="2147483647" step="1" />
            </FormField>
          </template>
        </div>

        <p v-if="optionsLoading" class="field-hint" role="status">Loading selection options…</p>
        <p v-if="optionsError" class="form-error" role="alert">{{ optionsError }}</p>
        <button v-if="optionsError" class="button button-secondary" type="button" @click="loadOptions">Retry loading options</button>
        <p v-if="kind === 'flights' && modelsLoading" class="field-hint" role="status">Loading models for the selected pilot…</p>
        <p v-if="kind === 'flights' && modelOptionsError" class="form-error" role="alert">{{ modelOptionsError }}</p>
        <button v-if="kind === 'flights' && modelOptionsError" class="button button-secondary" type="button" @click="changeFlightPilot">Retry model loading</button>
        <p v-if="kind === 'flights' && airfieldOptionsError" class="form-error" role="alert">{{ airfieldOptionsError }}</p>
        <button v-if="kind === 'flights' && airfieldOptionsError" class="button button-secondary" type="button" @click="changeFlightPilot">Retry airfield loading</button>
        <p v-if="kind === 'flights' && noModelsForPilot" class="field-hint" role="status">No models are associated with this pilot.</p>
        <p v-if="noAirfieldsForPilot" class="field-hint" role="status">No airfields are available for this pilot.</p>
        <p v-if="(kind === 'models' || kind === 'flights') && !optionsLoading && !optionsError && pilots.length === 0"
          class="field-hint" role="status">No pilot profiles are available.</p>
        <p v-if="duplicatePilotNames" class="form-error" role="alert">
          Multiple pilot profiles have the same visible name. Resolve the profile ambiguity before selecting.
        </p>
        <p v-if="kind === 'flights' && modelNameAmbiguous" class="form-error" role="alert">
          Multiple associated models have the same visible name. Resolve the model list before selecting.
        </p>
        <p v-if="formError" class="form-error" role="alert"><CircleAlert :size="16" /> {{ formError }}</p>
        <div v-if="kind === 'flights'" class="flight-copy">
          <button ref="copyButton" class="button button-secondary" type="button"
            :disabled="copyBusy" @click="requestCopyLastFlight">Copy last flight</button>
          <p v-if="copyMessage" class="field-hint" role="status">{{ copyMessage }}</p>
          <p v-if="copyError" class="form-error" role="alert">{{ copyError }}</p>
        </div>
        <div class="form-actions">
          <button class="button button-secondary" type="button" @click="$emit('close')">Cancel</button>
          <button class="button button-primary" type="submit" :disabled="busy || submissionBlocked">
            <LoaderCircle v-if="busy" class="spin" :size="15" /><Save v-else :size="15" />
            {{ busy ? 'Saving…' : `Save ${resourceLabels[kind].singular}` }}
          </button>
        </div>
      </form>
      </section>
    </div>
  </Teleport>
  <Teleport to="body">
    <div v-if="pickerOpen" class="map-picker-backdrop" @click.self="cancelPicker">
      <section class="map-picker-panel" role="dialog" aria-modal="true"
        aria-labelledby="airfield-map-picker-title" @keydown.esc.stop.prevent="cancelPicker">
        <header class="modal-header">
          <div><p class="eyebrow">AIRFIELD / LOCATION</p><h2 id="airfield-map-picker-title">Choose coordinates on map</h2></div>
          <button ref="pickerClose" class="icon-button modal-close" type="button" aria-label="Close map picker" @click="cancelPicker"><X :size="19" /></button>
        </header>
        <div class="map-picker-body">
          <p>Click a loaded map location, pan and zoom, or use the keyboard map controls. The map does not create an airfield.</p>
          <AirfieldMap :initial-center="pickerInitialCenter" :initial-zoom="pickerInitialZoom"
            :picker="true" :candidate="pickerCandidate" label="Choose airfield coordinates"
            @select-point="selectPickerPoint">
            <template #actions>
              <button class="button button-secondary" type="button" @click="cancelPicker">Cancel</button>
              <button class="button button-primary" type="button" :disabled="!pickerCandidate"
                @click="applyPickerCoordinates">Use these coordinates</button>
            </template>
          </AirfieldMap>
        </div>
      </section>
    </div>
  </Teleport>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { CircleAlert, LoaderCircle, Save, X } from '@lucide/vue'
import FormField from '../../components/FormField.vue'
import { ApiError } from '../../api/client'
import type {
  AirfieldResponse, BatteryResponse, FlightRequest, FlightResponse, ModelResponse, ModelStatus, ModelType,
  PilotResponse,
} from '../../api/types'
import { flightlogApi } from '../../services/flightlogApi'
import { useAuthStore } from '../../stores/auth'
import AirfieldMap from './AirfieldMap.vue'
import { isMapLatitude, type MapCenter } from './airfieldMapGeometry'
import { activeBatteriesForPilot, pilotsUserCanManage, toBatteryIds } from '../flights/flightRules'
import { evaluateBatteryCombination } from '../flights/batteryCombination'
import { flightCopyValues } from '../flights/flightCopy'
import { applyWeatherSuggestion, useWeatherSuggestion } from '../flights/weatherSuggestion'
import ModelImageField from './ModelImageField.vue'
import { modelSizeLabel } from './modelSizeLabel'
import { resourceLabels, type ResourceKind } from './resourceTypes'
import { fetchAllPages } from './resourcePaging'

const props = defineProps<{ open: boolean; kind: ResourceKind; copySource?: FlightResponse | null }>()
const emit = defineEmits<{ close: []; saved: [] }>()
const auth = useAuthStore()
const modelStatuses: ModelStatus[] = ['BUILDING', 'READY', 'MAINTENANCE_NEEDED', 'CRASHED', 'RETIRED']
const modelTypes: ModelType[] = ['PLANE', 'HELICOPTER', 'DRONE', 'OTHER']
type AirfieldType = NonNullable<AirfieldResponse['types']>[number]
const airfieldTypes: AirfieldType[] = ['CONVENTIONAL', 'SLOPE_SOARING', 'WATER_FLYING', 'HELIPAD', 'INDOOR', 'OTHER']
const imageFile = ref<File | null>(null)
const createdModelId = ref<number | null>(null)
const createdPilotId = ref<number | null>(null)
const pilots = ref<PilotResponse[]>([])
const models = ref<ModelResponse[]>([])
const batteries = ref<BatteryResponse[]>([])
const airfields = ref<AirfieldResponse[]>([])
const busy = ref(false)
const pickerOpen = ref(false)
const pickerCandidate = ref<MapCenter | null>(null)
const pickerInvoker = ref<HTMLButtonElement | null>(null)
const pickerClose = ref<HTMLButtonElement | null>(null)
const copyButton = ref<HTMLButtonElement | null>(null)
const copyBusy = ref(false)
const copyMessage = ref('')
const copyError = ref('')
const optionsLoading = ref(false)
const optionsError = ref('')
const modelsLoading = ref(false)
const modelOptionsError = ref('')
const airfieldOptionsError = ref('')
const formError = ref('')
const weatherSuggestionButton = ref<HTMLButtonElement | null>(null)
const {
  pending: weatherSuggestionPending,
  message: weatherSuggestionMessage,
  alertMessage: weatherSuggestionAlert,
  request: requestWeatherSuggestionRequest,
  invalidate: invalidateWeatherSuggestion,
} = useWeatherSuggestion()
const fieldErrors = reactive<Record<string, string>>({})
const form = reactive({ name: '', description: '', registration: '', latitude: '' as number | '',
  longitude: '' as number | '', elevationMeters: '' as number | '', types: [] as AirfieldType[],
  websiteUrl: '', madbId: '', pilotId: 0, ownerPilotId: null as number | null,
  visibility: 'PUBLIC' as 'PRIVATE' | 'PUBLIC',
  buildDate: '', status: 'BUILDING' as ModelStatus, type: '' as ModelType | '', cellCount: 3, capacity: 2200,
  cRating: '' as number | '', chargeCRating: '' as number | '', maxDischargeCRating: '' as number | '',
  manufacturer: '', batteryType: '', cycles: '' as number | '',
  purchaseDate: '', weightGrams: '' as number | '', minCells: '' as number | '', maxCells: '' as number | '',
  minCapacity: '' as number | '', maxCapacity: '' as number | '', minWeightGrams: '' as number | '',
  maxWeightGrams: '' as number | '', wingspanMm: '' as number | '', lengthMm: '' as number | '',
  emptyWeightGrams: '' as number | '', modelManufacturer: '', modelSourceUrl: '', modelNotes: '',
  modelId: 0, airfieldId: 0, batteryIds: [] as string[],
  batteryConnectionMode: '' as '' | 'SERIES' | 'PARALLEL', showAllBatteries: false,
  takeoffAt: '', durationSeconds: 300, takeoffLandingCount: 1, event: '',
  purpose: '', weather: '', temperatureCelsius: '', windSpeedKmh: '', windGustKmh: '',
  windDirectionDegrees: '', airPressureHpa: '', humidityPercent: '', sunDurationSeconds: '',
  weatherCategory: '', energyUsedWh: '', fuelUsedMl: '', motorRunTimeSeconds: '' })
const createHeading = computed(() => `Add ${resourceLabels[props.kind].singular}`)
const pickerHasDraftCenter = computed(() => {
  const latitude = coordinateNumber(form.latitude)
  const longitude = coordinateNumber(form.longitude)
  return Number.isFinite(latitude) && isMapLatitude(latitude)
    && Number.isFinite(longitude) && Math.abs(longitude) <= 180
})
const pickerInitialCenter = computed<MapCenter>(() => {
  const latitude = coordinateNumber(form.latitude)
  const longitude = coordinateNumber(form.longitude)
  return pickerHasDraftCenter.value
    ? { latitude, longitude }
    : { latitude: 20, longitude: 0 }
})
const pickerInitialZoom = computed(() => pickerHasDraftCenter.value ? 12 : 1)
const manualAirfieldCoverageNotice = computed(() => {
  const latitude = coordinateNumber(form.latitude)
  const longitude = coordinateNumber(form.longitude)
  return Number.isFinite(latitude) && latitude >= -90 && latitude <= 90
    && Number.isFinite(longitude) && Math.abs(longitude) <= 180 && !isMapLatitude(latitude)
})
const availableModels = computed(() => models.value)
const availableAirfieldOwners = computed(() => pilots.value)
const modelNameAmbiguous = computed(() => {
  const counts = new Map<string, number>()
  for (const model of availableModels.value) {
    const name = model.name ?? ''
    counts.set(name, (counts.get(name) ?? 0) + 1)
  }
  return [...counts.values()].some((count) => count > 1)
})
const noModelsForPilot = computed(() => props.kind === 'flights' && Boolean(form.pilotId)
  && !modelsLoading.value && !modelOptionsError.value && models.value.length === 0)
const noAirfieldsForPilot = computed(() => props.kind === 'flights' && Boolean(form.pilotId)
  && !modelsLoading.value && !airfieldOptionsError.value && airfields.value.length === 0)
const availableBatteries = computed(() => activeBatteriesForPilot(batteries.value, form.pilotId))
const selectedBatteries = computed(() => availableBatteries.value
  .filter((battery) => form.batteryIds.includes(String(battery.id))))
const selectedModel = computed(() => models.value.find((model) => model.id === form.modelId))
const activeGuide = computed(() => selectedModel.value?.batteryCompatibility ?? null)
const combinationBatteries = computed(() => selectedBatteries.value.map((battery) => ({
  id: battery.id ?? 0,
  cellCount: battery.cellCount ?? 0,
  capacity: Number(battery.capacity ?? 0),
  weightGrams: battery.weightGrams == null ? null : Number(battery.weightGrams),
})))
const combinationResult = computed(() => evaluateBatteryCombination(
  combinationBatteries.value, form.batteryConnectionMode || null, activeGuide.value))
const finalCombinationResult = computed(() => evaluateBatteryCombination(
  combinationBatteries.value, form.batteryConnectionMode || null, activeGuide.value, true))
const combinationSummary = computed(() => {
  const result = combinationResult.value
  return `Effective cells: ${result.cells ?? 'not determined'} · Capacity: ${result.capacityExact ?? 'not determined'} mAh · `
    + `Combined weight: ${result.weightUnknown ? 'unknown' : result.weightGramsExact == null ? 'not applicable' : `${result.weightGramsExact} g`}`
    + ` · Mode: ${form.batteryConnectionMode || 'not specified'}`
})
const showAllWarning = computed(() => form.showAllBatteries && finalCombinationResult.value.status === 'INCOMPATIBLE')
const submissionBlocked = computed(() => props.kind === 'flights'
  && ((form.batteryIds.length >= 2 && !form.batteryConnectionMode)
    || (finalCombinationResult.value.status === 'INCOMPATIBLE' && !form.showAllBatteries)))
const visibleBatteries = computed(() => availableBatteries.value.filter((battery) =>
  form.showAllBatteries || form.batteryIds.includes(String(battery.id)) || !isBatteryIncompatible(battery)))

function isBatteryIncompatible(battery: BatteryResponse): boolean {
  if (form.batteryIds.includes(String(battery.id))) {
    return combinationResult.value.parallelCellMismatch || combinationResult.value.upperBoundViolation
  }
  const candidate = [...selectedBatteries.value, battery].map((item) => ({
    id: item.id ?? 0,
    cellCount: item.cellCount ?? 0,
    capacity: Number(item.capacity ?? 0),
    weightGrams: item.weightGrams == null ? null : Number(item.weightGrams),
  }))
  const evaluation = evaluateBatteryCombination(candidate, form.batteryConnectionMode || null, activeGuide.value)
  return evaluation.parallelCellMismatch || evaluation.upperBoundViolation
}
const duplicatePilotNames = computed(() => {
  const names = pilots.value.map((pilot) => pilot.name ?? '')
  return new Set(names).size !== names.length
})
let modelLoadGeneration = 0
let airfieldSaveGeneration = 0
let optionsGeneration = 0
let flightCopyGeneration = 0
let copySourceOperation = 0
let editorOpening = false
let editorActive = true

onBeforeUnmount(() => {
  editorActive = false
  airfieldSaveGeneration++
  optionsGeneration++
  modelLoadGeneration++
  copySourceOperation++
  invalidateFlightCopy()
  invalidateWeatherSuggestion()
})

function invalidateFlightCopy(): void {
  flightCopyGeneration++
  copyBusy.value = false
  copyMessage.value = ''
  copyError.value = ''
}

function flightCopyOptions() {
  return {
    pilotId: form.pilotId,
    models: models.value,
    airfields: airfields.value,
    batteries: batteries.value,
  }
}

async function requestCopyLastFlight(): Promise<void> {
  if (copyBusy.value) return
  copyMessage.value = ''
  copyError.value = ''
  const pilotId = form.pilotId
  if (!pilotId) {
    copyMessage.value = 'Select a pilot first.'
    return
  }
  const operation = ++flightCopyGeneration
  copyBusy.value = true
  try {
    const page = await flightlogApi.flights.list({
      pilotId, sort: 'takeoffAt', order: 'desc', page: 0, size: 1,
    })
    if (operation !== flightCopyGeneration || !props.open || !editorActive
      || form.pilotId !== pilotId) return
    const source = page?.content?.[0]
    if (!source) {
      copyMessage.value = 'No previous flight to copy.'
      return
    }
    const result = flightCopyValues(source, flightCopyOptions())
    Object.assign(form, result.values)
    copyMessage.value = result.message
    if (operation === flightCopyGeneration) copyBusy.value = false
    await nextTick()
    if (operation === flightCopyGeneration && props.open && editorActive) {
      copyButton.value?.focus()
    }
  } catch (cause) {
    if (operation !== flightCopyGeneration || !props.open || !editorActive) return
    copyError.value = cause instanceof ApiError ? cause.message : 'Unable to copy the last flight.'
  } finally {
    if (operation === flightCopyGeneration) copyBusy.value = false
  }
}

async function applyCopySource(source: FlightResponse): Promise<void> {
  const operation = ++copySourceOperation
  copyError.value = ''
  copyMessage.value = ''
  form.pilotId = source.pilotId
  await changeFlightPilot()
  if (operation !== copySourceOperation || !props.open || !editorActive
    || props.kind !== 'flights' || props.copySource !== source) return
  const result = flightCopyValues(source, flightCopyOptions())
  Object.assign(form, result.values)
  copyMessage.value = result.message
}

function handleFlightPilotChange(): void {
  copySourceOperation++
  invalidateFlightCopy()
  void changeFlightPilot()
}

async function requestWeatherSuggestion(): Promise<void> {
  const outcome = await requestWeatherSuggestionRequest(
    { airfieldId: form.airfieldId, takeoffAt: form.takeoffAt },
    (suggestion) => applyWeatherSuggestion(form, suggestion),
  )
  if (outcome !== 'stale') {
    await nextTick()
    weatherSuggestionButton.value?.focus()
  }
}

function nullableNumber(value: string | number): number | null {
  return value === '' ? null : Number(value)
}

function batteryGuideRequest() {
  const guide = {
    minCells: nullableNumber(form.minCells),
    maxCells: nullableNumber(form.maxCells),
    minCapacity: nullableNumber(form.minCapacity),
    maxCapacity: nullableNumber(form.maxCapacity),
    minWeightGrams: nullableNumber(form.minWeightGrams),
    maxWeightGrams: nullableNumber(form.maxWeightGrams),
  }
  return Object.values(guide).some((bound) => bound !== null) ? guide : null
}

function humanize(value: string): string {
  return value.replaceAll('_', ' ').toLowerCase().replace(/(^| )\w/g, (letter) => letter.toUpperCase())
}

function resetForm(): void {
  pickerOpen.value = false
  pickerCandidate.value = null
  Object.assign(form, { name: '', description: '', registration: '', latitude: '', longitude: '', pilotId: 0,
    ownerPilotId: null, visibility: auth.hasRole('PILOT') ? 'PRIVATE' : 'PUBLIC',
    elevationMeters: '', types: [], websiteUrl: '', madbId: '',
    buildDate: '', status: 'BUILDING', type: '', cellCount: 3, capacity: 2200, cRating: '', chargeCRating: '',
    maxDischargeCRating: '', manufacturer: '', batteryType: '', cycles: '', purchaseDate: '',
    weightGrams: '', minCells: '', maxCells: '', minCapacity: '', maxCapacity: '',
    minWeightGrams: '', maxWeightGrams: '', wingspanMm: '', lengthMm: '', emptyWeightGrams: '',
    modelManufacturer: '', modelSourceUrl: '', modelNotes: '', modelId: 0, airfieldId: 0, batteryIds: [],
    batteryConnectionMode: '', showAllBatteries: false,
    takeoffAt: new Date(Date.now() - new Date().getTimezoneOffset() * 60_000)
      .toISOString().slice(0, 16), durationSeconds: 300, takeoffLandingCount: 1, event: '',
    purpose: '', weather: '', temperatureCelsius: '', windSpeedKmh: '', windGustKmh: '',
    windDirectionDegrees: '', airPressureHpa: '', humidityPercent: '', sunDurationSeconds: '',
    weatherCategory: '', energyUsedWh: '', fuelUsedMl: '', motorRunTimeSeconds: '' })
  Object.keys(fieldErrors).forEach((key) => delete fieldErrors[key])
  formError.value = ''
  copySourceOperation++
  invalidateFlightCopy()
  invalidateWeatherSuggestion()
  optionsError.value = ''
  optionsLoading.value = false
  modelsLoading.value = false
  modelOptionsError.value = ''
  airfieldOptionsError.value = ''
  imageFile.value = null
  createdModelId.value = null
  createdPilotId.value = null
}

function coordinateNumber(value: number | string): number {
  if (typeof value === 'string' && value.trim() === '') return Number.NaN
  return Number(value)
}

function validPickerPoint(point: MapCenter): boolean {
  return Number.isFinite(point.latitude) && Number.isFinite(point.longitude)
    && point.latitude >= -90 && point.latitude <= 90
    && point.longitude >= -180 && point.longitude <= 180
    && isMapLatitude(point.latitude)
}

async function openPicker(): Promise<void> {
  if (props.kind !== 'airfields') return
  const latitude = coordinateNumber(form.latitude)
  const longitude = coordinateNumber(form.longitude)
  pickerCandidate.value = validPickerPoint({ latitude, longitude }) ? { latitude, longitude } : null
  pickerOpen.value = true
  await nextTick()
  pickerClose.value?.focus()
}

function selectPickerPoint(point: MapCenter): void {
  if (validPickerPoint(point)) pickerCandidate.value = point
}

async function restorePickerFocus(): Promise<void> {
  await nextTick()
  pickerInvoker.value?.focus()
}

async function cancelPicker(): Promise<void> {
  pickerCandidate.value = null
  pickerOpen.value = false
  await restorePickerFocus()
}

async function applyPickerCoordinates(): Promise<void> {
  const candidate = pickerCandidate.value
  if (!candidate || !validPickerPoint(candidate)) return
  form.latitude = candidate.latitude
  form.longitude = candidate.longitude
  pickerCandidate.value = null
  pickerOpen.value = false
  await restorePickerFocus()
}

function onEditorEscape(): void {
  if (!pickerOpen.value) emit('close')
}

async function loadOptions(): Promise<void> {
  if (props.kind === 'pilots') return
  const generation = ++optionsGeneration
  optionsLoading.value = true
  optionsError.value = ''
  try {
    const allPilots = await fetchAllPages((page) => flightlogApi.pilots.list(page))
    if (!props.open || optionsGeneration !== generation) return
    pilots.value = pilotsUserCanManage(allPilots, auth.session?.userId, auth.role)
    if (props.kind === 'models') {
      const allModels = await fetchAllPages((page) => flightlogApi.models.list(page))
      if (!props.open || optionsGeneration !== generation) return
      models.value = allModels
    }
    if (props.kind === 'flights') {
      const allAirfields = await fetchAllPages((page) => flightlogApi.airfields.list(page))
      if (!props.open || optionsGeneration !== generation) return
      airfields.value = allAirfields
      const allBatteries = await fetchAllPages((page) => flightlogApi.batteries.list(page))
      if (!props.open || optionsGeneration !== generation) return
      batteries.value = allBatteries
    }
  } catch (cause) {
    if (props.open && optionsGeneration === generation) {
      optionsError.value = cause instanceof ApiError ? cause.message : 'Could not load selection options.'
    }
  } finally {
    if (optionsGeneration === generation) optionsLoading.value = false
  }
}

async function changeFlightPilot(): Promise<void> {
  const operation = ++modelLoadGeneration
  form.modelId = 0
  form.batteryIds = []
  form.batteryConnectionMode = ''
  models.value = []
  airfields.value = []
  form.airfieldId = 0
  airfieldOptionsError.value = ''
  modelOptionsError.value = ''
  const pilotId = form.pilotId
  if (!pilotId) {
    modelsLoading.value = false
    return
  }
  modelsLoading.value = true
  let modelsLoaded = false
  try {
    const allPages = async (): Promise<ModelResponse[]> => {
      const first = await flightlogApi.models.list(0, 20, pilotId)
      const content = [...first.content]
      for (let page = 1; page < first.totalPages; page++) {
        content.push(...(await flightlogApi.models.list(page, 20, pilotId)).content)
      }
      return content
    }
    const results = await allPages()
    if (modelLoadGeneration !== operation || form.pilotId !== pilotId) return
    models.value = results
    modelsLoaded = true
    const fields = await fetchAllPages((page) => flightlogApi.airfields.list(page, 20, pilotId))
    if (modelLoadGeneration === operation && form.pilotId === pilotId) {
      airfields.value = fields
      if (!fields.some((field) => field.id === form.airfieldId)) form.airfieldId = 0
    }
  } catch (cause) {
    if (modelLoadGeneration === operation && form.pilotId === pilotId) {
      const message = cause instanceof ApiError ? cause.message : 'Could not load selection options.'
      if (modelsLoaded) airfieldOptionsError.value = message
      else modelOptionsError.value = `Could not load models for this pilot: ${message}`
    }
  } finally {
    if (modelLoadGeneration === operation && form.pilotId === pilotId) modelsLoading.value = false
  }
}

async function savePilot(): Promise<boolean> {
  if (createdPilotId.value === null) {
    const pilot = await flightlogApi.pilots.create({ name: form.name, description: form.description,
      registration: form.registration || undefined })
    createdPilotId.value = pilot.id ?? null
  }
  if (!imageFile.value || createdPilotId.value === null) return true
  try {
    await flightlogApi.pilots.uploadImage(createdPilotId.value, imageFile.value)
    return true
  } catch (cause) {
    const reason = cause instanceof ApiError ? cause.message : 'Unexpected error.'
    formError.value = `The pilot was saved, but its image could not be uploaded: ${reason} `
      + 'Choose another image and save again, or close this form.'
    emit('saved')
    return false
  }
}

async function saveModel(): Promise<boolean> {
  if (createdModelId.value === null) {
    const model = await flightlogApi.models.create({ pilotId: form.pilotId, name: form.name,
      buildDate: form.buildDate || undefined, status: form.status, type: form.type as ModelType,
      batteryCompatibility: batteryGuideRequest() ?? undefined,
      wingspanMm: nullableNumber(form.wingspanMm), lengthMm: nullableNumber(form.lengthMm),
      weightGrams: nullableNumber(form.emptyWeightGrams),
      manufacturer: form.modelManufacturer.trim() || null,
      sourceUrl: form.modelSourceUrl.trim() || null,
      notes: form.modelNotes.trim() || null })
    createdModelId.value = model.id ?? null
  }
  if (!imageFile.value || createdModelId.value === null) return true
  try {
    await flightlogApi.models.uploadImage(createdModelId.value, imageFile.value)
    return true
  } catch (cause) {
    const reason = cause instanceof ApiError ? cause.message : 'Unexpected error.'
    formError.value = `The model was saved, but its image could not be uploaded: ${reason} `
      + 'Choose another image and save again, or close this form.'
    emit('saved')
    return false
  }
}

async function submit(): Promise<void> {
  formError.value = ''
  Object.keys(fieldErrors).forEach((key) => delete fieldErrors[key])
  if (submissionBlocked.value) {
    formError.value = form.batteryIds.length >= 2 && !form.batteryConnectionMode
      ? 'Choose Series or Parallel before saving two or more batteries.'
      : 'Adjust the selection or enable Show all to save this incompatible combination.'
    return
  }
  if ((props.kind === 'models' || props.kind === 'batteries') && !form.pilotId) {
    fieldErrors.pilotId = 'Select a pilot.'
    return
  }
  if (props.kind === 'models' && !form.type) {
    fieldErrors.type = 'Select a model type.'
    return
  }
  if (props.kind === 'flights' && (!Number.isInteger(form.takeoffLandingCount)
      || form.takeoffLandingCount < 1 || form.takeoffLandingCount > 2147483647)) {
    fieldErrors.takeoffLandingCount = 'Enter a whole number from 1 to 2147483647.'
    return
  }
  if (props.kind === 'airfields') {
    if (auth.hasRole('PILOT') && !form.ownerPilotId) {
      fieldErrors.ownerPilotId = 'Select a pilot profile that you currently manage.'
      return
    }
    const latitude = coordinateNumber(form.latitude)
    const longitude = coordinateNumber(form.longitude)
    if (!Number.isFinite(latitude) || latitude < -90 || latitude > 90) {
      fieldErrors.latitude = 'Enter a latitude from -90 to 90.'
    }
    if (!Number.isFinite(longitude) || longitude < -180 || longitude > 180) {
      fieldErrors.longitude = 'Enter a longitude from -180 to 180.'
    }
    const elevation = nullableNumber(form.elevationMeters)
    if (elevation !== null && (!Number.isFinite(elevation) || elevation < -100000 || elevation > 100000)) {
      fieldErrors.elevationMeters = 'Enter an elevation from -100000 to 100000 metres.'
    }
    if (fieldErrors.latitude || fieldErrors.longitude || fieldErrors.elevationMeters) return
  }
  busy.value = true
  const airfieldSave = props.kind === 'airfields' ? ++airfieldSaveGeneration : 0
  const isCurrentAirfieldSave = () => props.kind !== 'airfields'
    || (editorActive && airfieldSave === airfieldSaveGeneration)
  try {
    switch (props.kind) {
      case 'pilots':
        if (!(await savePilot())) return
        break
      case 'models':
        if (!(await saveModel())) return
        break
      case 'airfields':
        await flightlogApi.airfields.create({ name: form.name, latitude: coordinateNumber(form.latitude),
          longitude: coordinateNumber(form.longitude), elevationMeters: nullableNumber(form.elevationMeters),
          types: [...form.types], websiteUrl: form.websiteUrl || null, madbId: form.madbId || null,
          ...(form.ownerPilotId == null ? {} : { ownerPilotId: form.ownerPilotId }),
          ...(auth.hasRole('PILOT') || form.visibility === 'PRIVATE'
            ? { visibility: form.visibility } : {}) })
        break
      case 'batteries':
        await flightlogApi.batteries.create({ pilotId: form.pilotId, name: form.name, cellCount: form.cellCount,
          capacity: form.capacity, cRating: nullableNumber(form.cRating), chargeCRating: nullableNumber(form.chargeCRating),
          maxDischargeCRating: nullableNumber(form.maxDischargeCRating), manufacturer: form.manufacturer || null,
          batteryType: form.batteryType || null, cycles: nullableNumber(form.cycles), purchaseDate: form.purchaseDate || null,
          weightGrams: nullableNumber(form.weightGrams) })
        break
      case 'flights':
        await flightlogApi.flights.create({ pilotId: form.pilotId, modelId: form.modelId,
          airfieldId: form.airfieldId, batteryIds: toBatteryIds(form.batteryIds),
          takeoffAt: new Date(form.takeoffAt).toISOString(), durationSeconds: form.durationSeconds,
          takeoffLandingCount: form.takeoffLandingCount,
          event: form.event || undefined,
          batteryConnectionMode: form.batteryConnectionMode || undefined,
          purpose: (form.purpose || null) as FlightRequest['purpose'],
          weather: form.weather.trim() || null,
          temperatureCelsius: nullableNumber(form.temperatureCelsius),
          windSpeedKmh: nullableNumber(form.windSpeedKmh),
          windGustKmh: nullableNumber(form.windGustKmh),
          windDirectionDegrees: nullableNumber(form.windDirectionDegrees),
          airPressureHpa: nullableNumber(form.airPressureHpa),
          humidityPercent: nullableNumber(form.humidityPercent),
          sunDurationSeconds: nullableNumber(form.sunDurationSeconds),
          weatherCategory: (form.weatherCategory || null) as FlightRequest['weatherCategory'],
          energyUsedWh: nullableNumber(form.energyUsedWh),
          fuelUsedMl: nullableNumber(form.fuelUsedMl),
          motorRunTimeSeconds: nullableNumber(form.motorRunTimeSeconds) })
        break
    }
    if (!isCurrentAirfieldSave()) {
      // The write still succeeded: refresh the owning register, but never close a newer draft.
      if (props.kind === 'airfields' && editorActive) emit('saved')
      return
    }
    emit('saved')
    emit('close')
  } catch (cause) {
    if (!isCurrentAirfieldSave()) return
    if (cause instanceof ApiError) {
      Object.assign(fieldErrors, cause.fieldErrors)
      formError.value = cause.status === 403 ? 'The server denied this action for your account.' : cause.message
    } else {
      formError.value = 'Unable to save this record. Try again.'
    }
  } finally {
    if (isCurrentAirfieldSave()) busy.value = false
  }
}

watch(() => [form.airfieldId, form.takeoffAt, props.kind], () => {
  invalidateWeatherSuggestion()
})

watch(() => props.open, async (open) => {
  if (!open) {
    optionsGeneration++
    modelLoadGeneration++
    copySourceOperation++
    editorOpening = false
    optionsLoading.value = false
    modelsLoading.value = false
    invalidateFlightCopy()
    invalidateWeatherSuggestion()
    if (props.kind === 'airfields') {
      airfieldSaveGeneration++
      busy.value = false
    }
    return
  }
  editorOpening = true
  resetForm()
  try {
    await loadOptions()
    if (!props.open || !editorActive || props.kind !== 'flights' || !props.copySource) return
    await applyCopySource(props.copySource)
  } finally {
    editorOpening = false
  }
}, { immediate: true })

watch(() => props.copySource, (source) => {
  if (editorOpening) return
  if (!props.open || !editorActive || props.kind !== 'flights' || !source) return
  void applyCopySource(source)
})
</script>

<style scoped>
.flight-copy { display: flex; flex-wrap: wrap; align-items: center; gap: 8px 12px; margin-top: 10px; }
.flight-copy p { margin: 0; }
.multi-select { min-height: 92px; padding: 6px; }
.multi-select option { padding: 5px 7px; }
.airfield-type-options { display: grid; grid-template-columns: repeat(auto-fit, minmax(150px, 1fr)); gap: 8px; }
.map-picker-backdrop { position: fixed; z-index: 70; inset: 0; display: grid; place-items: center; padding: 12px; background: var(--c-rgba-rgb22332762); }
.map-picker-panel { width: min(940px, 100%); max-height: 95vh; min-height: 0; overflow: auto; padding: 16px; background: var(--c-f8f9f6); border: 1px solid var(--c-e3e8df); border-radius: 6px; box-shadow: 0 24px 80px var(--c-rgba-rgb16262030); }
.map-picker-body { display: grid; gap: 8px; }
.map-picker-body > p { margin: 0; color: var(--c-68786d); font-size: 12px; }
.map-coverage-message { margin: 0; padding: 9px 11px; color: var(--c-70452d); background: var(--c-fbf3ef); border-left: 3px solid var(--c-d45d3d); font-size: 11px; }
@media (max-width: 560px) { .map-picker-panel { max-height: 98vh; padding: 12px; } }
</style>