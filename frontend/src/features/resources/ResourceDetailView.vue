<template>
  <div class="page-enter">
    <div class="detail-back-row">
      <button class="button button-quiet" type="button" @click="goBack"><ArrowLeft :size="15" /> Back to {{ resourceLabels[kind].plural.toLowerCase() }}</button>
      <span v-if="kind === 'airfields'" class="mono">RECORD / {{ String(route.params.id).padStart(4, '0') }}</span>
    </div>

    <AsyncState :busy="busy" :error="error" :empty="!record" empty-title="Record not found"
      empty-message="This record may have been removed or is not available." @retry="load">
      <template v-if="record">
        <header class="page-heading detail-heading" :class="{ 'airfield-heading': kind === 'airfields', 'editable-heading': kind !== 'airfields' }">
          <div class="detail-title">
            <ModelImage v-if="kind === 'models' || kind === 'pilots'" :src="recordImageUrl" :version="imageVersion" :alt="`${title} image`" size="lg" />
            <div class="detail-title-copy">
              <span class="eyebrow">{{ resourceLabels[kind].eyebrow }} / RECORD</span>
              <h1>{{ title }}</h1>
              <p>{{ subtitle }}</p>
              <span v-if="kind === 'airfields' && canEdit && !editing" class="detail-icon-wrap detail-edit-slot">
                <button ref="editTrigger" class="icon-button detail-header-icon" type="button"
                  aria-label="Edit details" aria-describedby="airfield-edit-tooltip"
                  @mouseenter="editTooltipOpen = true" @mouseleave="editTooltipOpen = false"
                  @focus="editTooltipOpen = true" @blur="editTooltipOpen = false"
                  @keydown.escape.stop.prevent="editTooltipOpen = false"
                  @click="openAirfieldEdit">
                  <Pencil :size="16" />
                </button>
                <span v-show="editTooltipOpen" id="airfield-edit-tooltip" class="icon-tooltip" role="tooltip">Edit details</span>
              </span>
              <span v-if="kind !== 'airfields' && canEdit && !editing" class="detail-icon-wrap detail-edit-slot">
                <button ref="editTrigger" class="icon-button detail-header-icon" type="button"
                  aria-label="Edit details" aria-describedby="detail-edit-tooltip"
                  @mouseenter="editTooltipOpen = true" @mouseleave="editTooltipOpen = false"
                  @focus="editTooltipOpen = true" @blur="editTooltipOpen = false"
                  @keydown.escape.stop.prevent="editTooltipOpen = false"
                  @click="openEdit">
                  <Pencil :size="16" />
                </button>
                <span v-show="editTooltipOpen" id="detail-edit-tooltip" class="icon-tooltip" role="tooltip">Edit details</span>
              </span>
              <span v-if="kind === 'flights' && canEdit && !editing" class="detail-icon-wrap detail-copy-slot">
                <button class="icon-button detail-header-icon" type="button"
                  aria-label="Copy flight" aria-describedby="flight-copy-tooltip"
                  @mouseenter="copyTooltipOpen = true" @mouseleave="copyTooltipOpen = false"
                  @focus="copyTooltipOpen = true" @blur="copyTooltipOpen = false"
                  @keydown.escape.stop.prevent="copyTooltipOpen = false" @click="copyFlight">
                  <Copy :size="16" />
                </button>
                <span v-show="copyTooltipOpen" id="flight-copy-tooltip" class="icon-tooltip" role="tooltip">Copy flight</span>
              </span>
              <span v-if="kind === 'flights' && canEdit && !editing" class="detail-delete-control">
                <button ref="deleteTrigger" class="button button-danger button-small" type="button"
                  @click="openDeleteDialog">Delete flight</button>
              </span>
              <div v-if="kind === 'airfields'" class="airfield-header-meta">
                <span class="detail-badge" :aria-label="`Owner profile: ${airfieldOwnerLabel}`">{{ airfieldOwnerLabel }}</span>
                <span class="detail-badge" :aria-label="`Visibility: ${airfieldVisibilityLabel}`">{{ airfieldVisibilityLabel }}</span>
                <span class="detail-badge" :aria-label="`Airfield ID: ${airfieldIdLabel}`">{{ airfieldIdLabel }}</span>
                <span v-if="safeWebsiteUrl" class="detail-icon-wrap">
                  <a :href="safeWebsiteUrl" target="_blank" rel="noopener noreferrer"
                    class="icon-button detail-header-icon detail-header-link"
                    :aria-label="`Website: ${safeWebsiteUrl}`" aria-describedby="airfield-website-tooltip"
                    @mouseenter="websiteTooltipOpen = true" @mouseleave="websiteTooltipOpen = false"
                    @focus="websiteTooltipOpen = true" @blur="websiteTooltipOpen = false"
                    @keydown.escape.stop.prevent="websiteTooltipOpen = false">
                    <ExternalLink :size="16" />
                  </a>
                  <span v-show="websiteTooltipOpen" id="airfield-website-tooltip" class="icon-tooltip" role="tooltip">{{ safeWebsiteUrl }}</span>
                </span>
                <span v-if="aeroclub" ref="aeroclubControl" class="detail-icon-wrap aeroclub-control"
                  @mouseenter="handleAeroclubPointerEnter" @mouseleave="handleAeroclubPointerLeave"
                  @focusin="handleAeroclubFocusIn" @focusout="handleAeroclubFocusOut"
                  @keydown.escape.stop.prevent="closeAeroclubFromEscape">
                  <button ref="aeroclubTrigger" class="icon-button detail-header-icon" type="button"
                    aria-label="Aeroclub source details" aria-haspopup="dialog"
                    :aria-expanded="aeroclubOpen ? 'true' : 'false'" aria-controls="airfield-aeroclub-popover"
                    @mouseenter="handleAeroclubPointerEnter" @mouseleave="handleAeroclubPointerLeave"
                    @focus="handleAeroclubFocusIn" @blur="handleAeroclubFocusOut"
                    @click="toggleAeroclub" @keydown.enter.prevent="toggleAeroclub" @keydown.space.prevent="toggleAeroclub"
                    @keypress.enter.prevent @keypress.space.prevent @keyup.enter.prevent @keyup.space.prevent>
                    <Info :size="16" />
                  </button>
                  <div v-if="aeroclubOpen" id="airfield-aeroclub-popover" class="aeroclub-popover" role="dialog"
                    aria-label="Aeroclub source"
                    @mouseenter="handleAeroclubPointerEnter" @mouseleave="handleAeroclubPointerLeave">
                    <div class="detail-cell"><span>Aeroclub club ID</span><strong>{{ aeroclub.clubId }}</strong></div>
                    <div v-if="aeroclub.vereinsnummer" class="detail-cell"><span>Vereinsnummer</span><strong>{{ aeroclub.vereinsnummer }}</strong></div>
                    <div v-if="aeroclub.zvr" class="detail-cell"><span>ZVR</span><strong>{{ aeroclub.zvr }}</strong></div>
                    <div v-if="safeOdaLink" class="detail-cell">
                      <span>ODA link</span>
                      <a :href="safeOdaLink" target="_blank" rel="noopener noreferrer">{{ safeOdaLink }}</a>
                    </div>
                    <div v-if="safeHomepage" class="detail-cell">
                      <span>Club homepage</span>
                      <a :href="safeHomepage" target="_blank" rel="noopener noreferrer">{{ safeHomepage }}</a>
                    </div>
                    <div class="detail-cell">
                      <span>Visibility</span>
                      <strong>Always public (linked to an Aeroclub source)</strong>
                    </div>
                    <div class="detail-cell">
                      <span>Last synchronized source values</span>
                      <strong>{{ aeroclub.baseline.name }} · {{ aeroclub.baseline.latitude }}, {{ aeroclub.baseline.longitude }}</strong>
                    </div>
                  </div>
                </span>
              </div>
              <div v-else-if="kind === 'batteries'" class="battery-header-meta">
                <span class="detail-badge" :aria-label="`Pilots: ${batteryPilotLabel}`">{{ batteryPilotLabel }}</span>
                <span class="detail-badge" :aria-label="`Cells: ${batteryCellsValue}`">{{ batteryCellsValue }} cells</span>
                <span class="detail-badge" :aria-label="`Capacity: ${batteryCapacityValue}`">{{ batteryCapacityValue }}</span>
                <span class="detail-badge" :aria-label="`Type: ${batteryTypeLabel}`">{{ batteryTypeLabel }}</span>
                <span v-if="recordStatus" class="detail-badge" :aria-label="`Status: ${batteryStatusLabel}`">{{ batteryStatusLabel }}</span>
              </div>
              <div v-else-if="kind === 'models'" class="model-header-meta">
                <span class="detail-badge" :aria-label="`Type: ${modelTypeLabel}`"><component :is="modelTypeIcon" class="model-type-icon" :size="14" aria-hidden="true" />{{ modelTypeLabel }}</span>
                <span class="detail-badge" :aria-label="`${modelSizeFieldLabel}: ${modelSizeValue}`">{{ modelSizeValue }}</span>
                <span class="detail-badge" :aria-label="`Status: ${modelStatusLabel}`">{{ modelStatusLabel }}</span>
                <span class="detail-badge" :aria-label="`Build date: ${modelBuildDateLabel}`">{{ modelBuildDateLabel }}</span>
                <span class="detail-badge" :aria-label="`Manufacturer: ${modelManufacturerLabel}`">{{ modelManufacturerLabel }}</span>
              </div>
            </div>
          </div>
          <span v-if="kind !== 'batteries' && kind !== 'models' && recordStatus" class="status-chip" :class="statusClass(recordStatus)">{{ humanize(recordStatus) }}</span>
        </header>

        <div class="detail-grid">
          <div v-for="item in detailFields" :key="item.label" class="detail-cell">
            <span>{{ item.label }}</span>
            <strong v-if="'health' in item" class="health-cell">
              <template v-if="isBatteryHealthKnown(item.health)">
                <span class="status-chip" :class="batteryHealthStatusClass(item.health)">{{ batteryHealthStatusText(item.health) }}</span>
                <span class="health-score">{{ batteryHealthScoreText(item.health) }}</span>
                <span class="health-trend" role="img" :aria-label="batteryHealthTrendLabel(item.health)">
                  <TrendingUp v-if="batteryHealthTrendKey(item.health) === 'IMPROVING'" :size="14" aria-hidden="true" />
                  <TrendingDown v-else-if="batteryHealthTrendKey(item.health) === 'DECLINING'" :size="14" aria-hidden="true" />
                  <Minus v-else-if="batteryHealthTrendKey(item.health) === 'STABLE'" :size="14" aria-hidden="true" />
                  <CircleHelp v-else :size="14" aria-hidden="true" />
                </span>
              </template>
              <span v-else class="cell-text health-unknown">Unknown</span>
            </strong>
            <strong v-else-if="item.href"><a :href="item.href" target="_blank" rel="noopener noreferrer">{{ item.value }}</a></strong>
            <strong v-else>{{ item.value }}</strong>
          </div>
        </div>
        <AttachmentSection v-if="kind === 'flights' && record" target-type="flights"
          :target-id="Number(record.id)" :can-manage="canEdit" />
        <ResourceStatisticsSection v-if="kind === 'pilots' || kind === 'models'"
          :kind="kind === 'pilots' ? 'pilots' : 'models'" :record-id="id" />
        <section v-if="kind === 'batteries'" class="detail-section battery-detail-health"
          aria-labelledby="battery-detail-health-title">
          <div class="section-band"><div><span>READ-ONLY HEALTH CHARTS</span><h2 id="battery-detail-health-title">Battery health</h2></div></div>
          <div class="detail-panel battery-detail-health-panel">
            <div v-if="batteryHealthBusy" class="inline-state battery-detail-health-loading" role="status">
              <p>Loading battery health charts…</p>
            </div>
            <div v-else-if="batteryHealthError" class="inline-state state-error" role="alert">
              <p>{{ batteryHealthError }}</p>
              <button class="button button-secondary" type="button" @click="retryBatteryHealth">Retry</button>
            </div>
            <div v-else class="battery-detail-health-grid">
              <BatteryHealthChart
                :title="BATTERY_HEALTH_TITLES.perCellResistanceOverTime"
                description="Scatter plot of each cell's recorded resistance over time for the current battery, with a per-cell linear trendline. Charges without recorded resistance are skipped."
                kind="scatter" x-label="Charge date (UTC)" y-label="Cell resistance (mΩ)"
                x-time :series="perCellResistanceCharts" />
              <BatteryHealthChart
                :title="BATTERY_HEALTH_TITLES.perCellVoltageDeviationOverTime"
                description="Scatter plot of each cell's voltage deviation from the pack average over time for the current battery, with a per-cell linear trendline."
                kind="scatter" x-label="Charge date (UTC)" y-label="Cell voltage deviation (V)"
                x-time :series="perCellVoltageDeviationCharts" />
              <BatteryHealthChart
                :title="BATTERY_HEALTH_TITLES.healthScoreOverTime"
                description="Scatter plot of the current battery's calculated health scores over time, with a linear trendline. Charges without a calculated score are skipped."
                kind="scatter" x-label="Charge date (UTC)" y-label="Health score"
                x-time y-integer :series="batteryHealthScoreCharts" />
            </div>
          </div>
        </section>
        <section v-if="kind === 'airfields' && (madbHref || (!safeWebsiteUrl && !madbHref))"
          class="detail-panel airfield-metadata" aria-label="Airfield links">
          <div v-if="madbHref" class="detail-cell">
            <span>MADB airfield</span>
            <a :href="madbHref" target="_blank" rel="noopener noreferrer">Open manual MADB link · {{ airfieldMadbId }}</a>
          </div>
          <p v-if="!safeWebsiteUrl && !madbHref" class="field-hint">No external links recorded.</p>
        </section>

        <section v-if="kind === 'airfields'" class="detail-section airfield-detail-map"
          aria-labelledby="airfield-detail-map-title">
          <div class="section-band"><div><span>STORED LOCATION</span><h2 id="airfield-detail-map-title">Airfield map</h2></div></div>
          <p v-if="!detailAirfieldMapPoints.length" class="map-coverage-message" role="note">
            This valid airfield latitude is outside Web Mercator imagery coverage. The exact stored coordinates remain readable above and are not moved or clamped on the map.
          </p>
          <AirfieldMap :points="detailAirfieldMapPoints" :initial-center="detailMapCenter"
            :initial-zoom="12" :interactive-markers="false" :label="`${title} airfield location map`" />
        </section>

        <AirfieldConditionsSection v-if="kind === 'airfields' && record"
          :airfield-id="Number(record.id)" />

        <section v-if="showManagePanel" class="detail-panel manage-panel">
          <div class="section-band"><div><span>RECORD ACTIONS</span><h2>Manage this {{ resourceLabels[kind].singular }}</h2></div>
            <button v-if="(kind === 'models' || kind === 'batteries') && auth.hasRole('ADMIN')" ref="associationTrigger"
              aria-label="Edit pilot associations"
              class="button button-secondary" type="button" @click="openAssociationEditor">Edit pilot associations</button>
          </div>


          <div v-if="kind === 'models'" class="inline-action-row">
            <label for="model-status-quick" class="field-label">Change status</label>
            <select id="model-status-quick" class="filter-select" :value="recordStatus" @change="changeStatus">
              <option v-for="status in modelStatuses" :key="status" :value="status">{{ humanize(status) }}</option>
            </select>
          </div>

          <div v-if="kind === 'pilots' && auth.hasRole('ADMIN')" class="manager-assignment">
            <div><strong>Assigned managers</strong><span>Administrator access</span></div>
            <div class="manager-controls">
              <select v-model.number="newManagerId" class="filter-select" aria-label="Select pilot manager">
                <option :value="0" disabled>Add a pilot manager</option>
                <option v-for="user in availableUsers" :key="user.id" :value="user.id">{{ user.username }} · {{ user.role }}</option>
              </select>
              <button class="button button-secondary" type="button" :disabled="!newManagerId" @click="addManager"><UserPlus :size="14" /> Assign</button>
            </div>
            <div class="manager-list">
              <div v-for="managerId in pilotManagers" :key="managerId" class="manager-tag">
                <span>{{ userNames.get(managerId) ?? 'Unnamed manager' }}</span>
                <button class="icon-button" type="button" :aria-label="`Remove manager ${managerId}`" @click="removeManager(managerId)"><X :size="14" /></button>
              </div>
              <span v-if="pilotManagers.length === 0" class="field-hint">No manager assigned.</span>
            </div>
          </div>

          <div v-if="kind === 'batteries' && recordStatus === 'ACTIVE'" class="retire-row">
            <div><strong>Retire this battery</strong><span>It remains visible in history but can no longer be charged or flown.</span></div>
            <button class="button button-danger" type="button" @click="confirmRetire"><Archive :size="14" /> Retire</button>
          </div>
        </section>
        <section v-if="kind === 'airfields' && canEdit" class="detail-section" aria-labelledby="airfield-shares-title">
          <div class="section-band"><div><span>ACCESS</span><h2 id="airfield-shares-title">Pilot shares</h2></div></div>
          <div class="detail-panel">
            <p v-if="shareError || sharesLoadError" class="form-error" role="alert">{{ shareError || sharesLoadError }}</p>
            <div class="share-grant-field">
              <label class="field-label" for="airfield-share-pilot">Share with pilot profile</label>
              <div class="inline-action-row share-action-row">
                <select ref="sharePilotSelect" id="airfield-share-pilot" v-model.number="sharePilotId" class="form-control">
                  <option :value="0">Select a pilot</option>
                  <option v-for="pilot in pilots" :key="pilot.id" :value="pilot.id">{{ pilot.name }} · profile {{ pilot.id }}</option>
                </select>
                <button class="button button-secondary" type="button" :disabled="shareBusy || !sharePilotId" @click="grantShare">Grant view access</button>
                <button v-if="sharePilotId" class="button button-quiet" type="button" :disabled="shareBusy" @click="cancelShare">Cancel</button>
              </div>
            </div>
            <div v-if="sharesBusy" role="status">Loading shares…</div>
            <div v-else-if="sharesLoadError" class="inline-action-row">
              <button class="button button-secondary" type="button" @click="() => loadShares()">Retry loading shares</button>
            </div>
            <ul v-else class="manager-list" aria-label="Shared pilot profiles">
              <li v-for="share in shares" :key="share.pilotId" class="manager-tag">
                <span>{{ share.pilotName }} · profile {{ share.pilotId }}</span>
                <button class="icon-button" type="button" :aria-label="`Revoke access for ${share.pilotName}`" :disabled="shareBusy" @click="revokeShare(share.pilotId)">Revoke</button>
              </li>
              <li v-if="shares.length === 0" class="field-hint">No pilot shares.</li>
            </ul>
          </div>
        </section>

        <section v-if="kind === 'pilots'" class="detail-section">
          <div class="section-band"><div><span>ASSOCIATED AIRCRAFT</span><h2>Models</h2></div><span>{{ models.length }} TOTAL</span></div>
          <div class="detail-panel">
            <AsyncState :busy="relatedBusy" :empty="models.length === 0" empty-title="No models for this pilot"
              empty-message="Models associated with this pilot appear here." @retry="loadRelated">
              <div class="related-list">
                <RouterLink v-for="model in models" :key="model.id" class="related-row"
                  :to="{ name: 'model-detail', params: { id: model.id }, query: route.query }">
                  <span class="related-main">{{ model.name }}<small>{{ humanize(model.type) }} · {{ model.pilots?.map((pilot) => pilot.name).join(', ') }}</small></span>
                  <ArrowUpRight :size="15" />
                </RouterLink>
              </div>
            </AsyncState>
          </div>
        </section>
        <section v-if="kind === 'pilots'" class="detail-section">
          <div class="section-band"><div><span>ASSOCIATED BATTERIES</span><h2>Batteries</h2></div><span>{{ batteries.length }} TOTAL</span></div>
          <div class="detail-panel">
            <AsyncState :busy="relatedBusy" :empty="batteries.length === 0" empty-title="No batteries for this pilot"
              empty-message="Batteries associated with this pilot appear here." @retry="loadRelated">
              <div class="related-list">
                <RouterLink v-for="battery in batteries" :key="battery.id" class="related-row"
                  :to="{ name: 'battery-detail', params: { id: battery.id }, query: route.query }">
                  <span class="related-main">{{ battery.name }}<small>{{ battery.cellCount }} cells · {{ battery.capacity }} mAh · {{ humanize(battery.status ?? '') }} · {{ battery.pilots?.map((pilot) => pilot.name).join(', ') }}</small></span>
                  <ArrowUpRight :size="15" />
                </RouterLink>
              </div>
            </AsyncState>
          </div>
        </section>
        <p v-if="kind === 'flights' && !canEdit && formError" class="form-error" role="alert">{{ formError }}</p>

        <template v-if="kind === 'models' || kind === 'pilots' || kind === 'airfields' || kind === 'batteries'">
          <section v-if="relatedFlights" class="detail-section">
            <div class="section-band"><div><span>FLIGHT HISTORY</span><h2>Recorded flights</h2></div><span>{{ relatedFlights.totalElements }} TOTAL</span></div>
            <div class="detail-panel">
              <AsyncState :busy="relatedBusy" :empty="relatedFlights.content.length === 0" empty-title="No flights in this history" empty-message="Recorded flights associated with this item will appear here." @retry="loadRelated">
                <div class="related-list">
                  <RouterLink v-for="flight in relatedFlights.content" :key="flight.id" class="related-row" :to="{ name: 'flight-detail', params: { id: flight.id }, query: route.query }">
                    <span class="related-date">{{ formatDate(flight.takeoffAt) }}</span>
                    <span class="related-main">{{ relatedFlightLabel(flight) }}<small>{{ flight.batteryIds?.length ?? 0 }} battery packs · {{ formatDuration(flight.durationSeconds) }} · {{ flight.takeoffLandingCount }} takeoffs and landings</small></span>
                    <ArrowUpRight :size="15" />
                  </RouterLink>
                </div>

              </AsyncState>
              <PaginationBar v-if="relatedFlights.totalPages > 1" :page="relatedPage" :total-pages="relatedFlights.totalPages" :total-elements="relatedFlights.totalElements" @change="loadRelated($event)" />
            </div>
          </section>

          <section v-if="kind === 'models'" class="detail-section">
            <div class="section-band"><div><span>MAINTENANCE / SERVICE LOG</span><h2>Maintenance history</h2></div>
              <button v-if="canManage" class="button button-secondary" type="button" @click="maintenanceOpen = !maintenanceOpen"><Plus :size="14" /> Add entry</button>
            </div>
            <div v-if="maintenanceOpen" class="detail-panel maintenance-form">
              <FormField label="Service date" field-id="maintenance-date" required><input id="maintenance-date" v-model="maintenanceDraft.date" class="form-control" type="date" required /></FormField>
              <label class="toggle-field"><input v-model="maintenanceDraft.testEntry" type="checkbox" /> Test entry</label>
              <div v-if="maintenanceError" class="form-error" role="alert">{{ maintenanceError }}</div>
              <button class="button button-primary" type="button" :disabled="saving" @click="addMaintenance"><Save :size="14" /> Record maintenance</button>
            </div>
            <div class="detail-panel">
              <AsyncState :busy="maintenanceBusy" :empty="maintenanceEntries.length === 0" empty-title="No maintenance recorded" empty-message="Maintenance entries can be recorded by an assigned pilot manager." @retry="loadMaintenance">
                <div class="maintenance-list"><MaintenanceHistoryItem v-for="entry in maintenanceEntries" :key="entry.id" :entry="entry" :can-correct="auth.hasRole('ADMIN')" :can-manage="canManage" @correct="correctMaintenance" /></div>
              </AsyncState>
              <PaginationBar v-if="maintenancePageData && maintenancePageData.totalPages > 1" :page="maintenancePage" :total-pages="maintenancePageData.totalPages" :total-elements="maintenancePageData.totalElements" @change="loadMaintenance($event)" />
            </div>
          </section>

          <section v-if="kind === 'batteries'" class="detail-section">
            <div class="section-band"><div><span>CHARGE CYCLE / CELL VOLTAGE</span><h2>Charge history</h2></div>
              <button v-if="canManage && recordStatus === 'ACTIVE'" ref="chargeTrigger" class="button button-primary" type="button" @click="chargeOpen = !chargeOpen"><BatteryCharging :size="15" /> Record charge</button>
            </div>
            <div v-if="chargeOpen" class="detail-panel charge-panel">
              <p class="charge-summary">{{ batteryCellCount }} cells · A known lifetime count advances once per successful charge; an unknown count remains unknown.</p>
              <form class="form-grid" @submit.prevent="submitCharge">
                <FormField label="Charged at" field-id="charge-date" required class="form-field-full"><input id="charge-date" v-model="chargeDraft.chargedAt" class="form-control" type="datetime-local" required /></FormField>
                <FormField label="Capacity charged (mAh)" field-id="charge-capacity" :error="chargeErrors.capacityCharged" required class="form-field-full"><input id="charge-capacity" v-model.number="chargeDraft.capacityCharged" class="form-control" type="number" min="0.01" step="any" required /></FormField>
                <div v-for="index in chargeDraft.cellVoltages.length" :key="index" class="form-field">
                  <label class="field-label" :for="`cell-voltage-${index}`">Cell {{ index }} pre-charge voltage</label>
                     <input :id="`cell-voltage-${index}`" v-model="chargeDraft.cellVoltages[index - 1]" class="form-control" type="number" min="0.01" max="6" step="0.001" required />
                  <span v-if="chargeErrors.cellVoltages" class="field-error">{{ chargeErrors.cellVoltages }}</span>
                </div>
                <div v-for="index in chargeDraft.cellResistances.length" :key="`resistance-${index}`" class="form-field">
                  <label class="field-label" :for="`cell-resistance-${index}`">Cell {{ index }} resistance (mΩ)</label>
                  <input :id="`cell-resistance-${index}`" v-model="chargeDraft.cellResistances[index - 1]" class="form-control" type="number" step="any"
                    :aria-invalid="Boolean(chargeErrors.cellResistances)" :aria-describedby="chargeErrors.cellResistances ? 'charge-resistance-error' : undefined" />
                  <span v-if="chargeErrors.cellResistances" id="charge-resistance-error" class="field-error">{{ chargeErrors.cellResistances }}</span>
                </div>
                <p v-if="chargeError" class="form-error form-field-full" role="alert">{{ chargeError }}</p>
                <div class="form-actions form-field-full"><button class="button button-secondary" type="button" @click="cancelCharge">Cancel</button><button class="button button-primary" type="submit" :disabled="saving"><Save :size="14" /> Save charge</button></div>
              </form>
            </div>
            <div class="detail-panel">
              <AsyncState :busy="chargeBusy" :empty="charges.length === 0" empty-title="No charges recorded" empty-message="Charge details, cell voltages, and any recorded resistance readings are stored here." @retry="loadCharges">
                <div class="charge-list">
                  <article v-for="charge in charges" :key="charge.id" class="charge-row">
                    <div class="charge-date"><strong>{{ formatDate(charge.chargedAt) }}</strong><span>{{ charge.capacityCharged }} mAh added</span></div>
                    <div class="voltage-list"><span v-for="(voltage, index) in charge.cellVoltages" :key="index">C{{ index + 1 }} <strong>{{ Number(voltage).toFixed(3) }}V</strong><template v-if="charge.cellResistances?.[index] !== undefined"> · {{ Number(charge.cellResistances[index]).toString() }} mΩ</template></span></div>
                  </article>
                </div>
              </AsyncState>
                 <PaginationBar v-if="chargePageData && chargePageData.totalPages > 1" :page="chargePage" :total-pages="chargePageData.totalPages" :total-elements="chargePageData.totalElements" @change="loadCharges($event)" />
            </div>
          </section>
        </template>

        <div class="detail-lower-grid">
          <section class="detail-section">
            <div class="section-band"><div><span>CLUB NOTES</span><h2>Comments</h2></div><span>{{ comments?.totalElements ?? 0 }} TOTAL</span></div>
            <div class="detail-panel">
              <AsyncState :busy="commentsBusy" :empty="(comments?.content.length ?? 0) === 0" empty-title="No comments yet" empty-message="Comments are append-only and visible with this record." @retry="loadComments">
                <div class="activity-list"><div v-for="comment in comments?.content" :key="comment.id" class="activity-item"><span class="activity-marker" /><div class="activity-copy"><strong>{{ comment.authorUsername }}</strong><span>{{ comment.text }}</span><time>{{ formatDate(comment.createdAt) }}</time></div></div></div>
              </AsyncState>
              <PaginationBar v-if="comments && comments.totalPages > 1" :page="commentPage" :total-pages="comments.totalPages" :total-elements="comments.totalElements" @change="loadComments($event)" />
              <form v-if="auth.isAuthenticated" class="comment-form" @submit.prevent="addComment">
                <label class="sr-only" for="comment-text">Add a comment</label>
                <textarea id="comment-text" v-model.trim="commentText" class="form-control" maxlength="2000" placeholder="Add a note to this record" required />
                <div class="comment-submit"><span v-if="commentError" class="field-error" role="alert">{{ commentError }}</span><button class="button button-secondary" type="submit" :disabled="!commentText || saving"><MessageSquare :size="14" /> Add comment</button></div>
              </form>
            </div>
          </section>
          <section class="detail-section">
            <div class="section-band"><div><span>IMMUTABLE RECORD</span><h2>Audit history</h2></div><span>{{ audit?.totalElements ?? 0 }} EVENTS</span></div>
            <div class="detail-panel">
              <AsyncState :busy="auditBusy" :empty="(audit?.content.length ?? 0) === 0" empty-title="No audit events" empty-message="Significant record changes appear here." @retry="loadAudit">
                <div class="activity-list"><div v-for="entry in audit?.content" :key="entry.id" class="activity-item"><span class="activity-marker audit-marker" /><div class="activity-copy"><strong>{{ humanize(entry.action) }}</strong><span>{{ entry.summary ?? 'No summary' }} · {{ entry.actorUsername ?? 'Unknown actor' }}</span><time>{{ formatDate(entry.createdAt) }}</time></div></div></div>
              </AsyncState>
              <PaginationBar v-if="audit && audit.totalPages > 1" :page="auditPage" :total-pages="audit.totalPages" :total-elements="audit.totalElements" @change="loadAudit($event)" />
            </div>
          </section>
        </div>
      </template>
    </AsyncState>

    <Teleport to="body">
      <div v-if="associationOpen" class="modal-backdrop" @click.self="cancelAssociationEditor">
        <section class="modal-panel" role="dialog" aria-modal="true" aria-labelledby="association-title">
          <header class="modal-header"><div><p class="eyebrow">{{ kind === 'models' ? 'MODEL' : 'BATTERY' }} / ADMINISTRATOR</p>
            <h2 id="association-title">Edit pilot associations</h2></div>
            <button class="icon-button modal-close" type="button" aria-label="Close association editor" @click="cancelAssociationEditor"><X :size="18" /></button>
          </header>
          <div class="modal-body">
            <p v-if="associationLoading" role="status">Loading all pilot profiles…</p>
            <p v-if="associationError" class="form-error" role="alert">{{ associationError }}</p>
            <fieldset v-if="!associationLoading && !associationError" class="association-options" :disabled="associationBusy">
              <legend>Associated pilots (at least one is required)</legend>
              <label v-for="pilot in pilots" :key="pilot.id" class="association-option">
                <input v-model="stagedPilotIds" type="checkbox" :value="pilot.id" />
                <span>{{ pilot.name }}</span>
              </label>
              <p v-if="duplicatePilotNames" class="form-error" role="alert">Pilot names are ambiguous. Resolve duplicate names before changing associations.</p>
              <p v-if="missingAssociatedPilotNames.length" class="form-error" role="alert">
                Associated pilots could not be loaded: {{ missingAssociatedPilotNames.join(', ') }}. Refresh pilot profiles before changing associations.
              </p>
            </fieldset>
            <div class="form-actions">
              <button class="button button-secondary" type="button" :disabled="associationBusy" @click="cancelAssociationEditor">Cancel</button>
              <button class="button button-primary" type="button"
                :disabled="associationBusy || associationLoading || Boolean(associationError) || stagedPilotIds.length === 0
                  || duplicatePilotNames || missingAssociatedPilotNames.length > 0"
                @click="saveAssociations">{{ associationBusy ? 'Saving…' : 'Save associations' }}</button>
            </div>
          </div>
        </section>
      </div>

      <div v-if="correction" class="modal-backdrop" @click.self="correction = null">
        <section class="modal-panel" role="dialog" aria-modal="true" aria-labelledby="correction-title">
          <header class="modal-header"><div><p class="eyebrow">ADMINISTRATOR / MAINTENANCE</p><h2 id="correction-title">Correct entry</h2></div><button class="icon-button modal-close" type="button" aria-label="Close" @click="correction = null"><X :size="18" /></button></header>
          <form class="modal-body" @submit.prevent="saveCorrection">
            <FormField label="Date" field-id="correct-date" required><input id="correct-date" v-model="correction.date" class="form-control" type="date" required /></FormField>
            <label class="toggle-field"><input v-model="correction.testEntry" type="checkbox" /> Test entry</label>
            <p v-if="formError" class="form-error" role="alert">{{ formError }}</p>
            <div class="form-actions"><button class="button button-secondary" type="button" @click="correction = null">Cancel</button><button class="button button-primary" :disabled="saving"><Save :size="14" /> Save correction</button></div>
          </form>
        </section>
      </div>

      <div v-if="deleteDialogOpen" class="modal-backdrop" @click.self="dismissDeleteDialog">
        <section ref="deleteDialog" class="modal-panel flight-delete-confirm" role="alertdialog" aria-modal="true"
          aria-labelledby="delete-flight-title" aria-describedby="delete-flight-description"
          @keydown.esc.stop.prevent="dismissDeleteDialog" @keydown.tab="trapDeleteFocus">
          <header class="modal-header">
            <div><p class="eyebrow">OPERATIONS / FLIGHT</p><h2 id="delete-flight-title">Delete flight?</h2></div>
          </header>
          <div class="modal-body">
            <p id="delete-flight-description">Delete this flight? The flight row and its battery links are removed. Its comments and audit history are kept with a stable historical target.</p>
            <p v-if="deleteError" class="form-error" role="alert"><CircleAlert :size="16" /> {{ deleteError }}</p>
            <div class="form-actions">
              <button ref="deleteCancelButton" class="button button-secondary" type="button" @click="dismissDeleteDialog">Cancel</button>
              <button class="button button-danger" type="button" :disabled="deleteBusy" @click="confirmDeleteFlight">
                <LoaderCircle v-if="deleteBusy" class="spin" :size="15" /><Trash2 v-else :size="15" /> Delete flight
              </button>
            </div>
          </div>
        </section>
      </div>

      <div v-if="kind === 'airfields' && canEdit && editing" class="modal-backdrop" @click.self="dismissAirfieldEdit">
        <section ref="airfieldEditDialog" class="modal-panel airfield-edit-modal" role="dialog" aria-modal="true"
          aria-labelledby="edit-airfield-title" @keydown.esc.stop.prevent="dismissAirfieldEdit"
          @keydown.tab="trapAirfieldEditFocus">
          <header class="modal-header">
            <div><p class="eyebrow">AIRFIELD / EDIT</p><h2 id="edit-airfield-title">Edit airfield</h2></div>
            <button class="icon-button modal-close" type="button" aria-label="Close form" @click="dismissAirfieldEdit"><X :size="19" /></button>
          </header>
          <form class="modal-body form-grid" @submit.prevent="saveEdit">
            <FormField label="Name" field-id="edit-airfield-name" required><input id="edit-airfield-name" v-model.trim="editDraft.name" class="form-control" required maxlength="120" /></FormField>
            <FormField label="Visibility" field-id="edit-airfield-visibility" required>
              <select id="edit-airfield-visibility" v-model="airfieldVisibilityDraft" class="form-control" required>
                <option value="PRIVATE" :disabled="!!aeroclub">Private</option>
                <option value="PUBLIC">Public to signed-in users</option>
              </select>
            </FormField>
            <p v-if="aeroclub" class="field-hint" role="note" data-testid="aeroclub-public-note">
              This airfield is linked to an Aeroclub source, so it is always public and cannot be made private.
            </p>
            <FormField v-if="auth.hasRole('ADMIN')" label="Owner pilot profile" field-id="edit-airfield-owner">
              <select id="edit-airfield-owner" v-model="airfieldOwnerDraft" class="form-control" :disabled="saving">
                <option :value="null">No pilot owner (ADMIN only)</option>
                <option v-for="pilot in pilots" :key="pilot.id" :value="pilot.id">
                  {{ pilot.name }} · profile {{ pilot.id }}
                </option>
              </select>
            </FormField>
            <FormField label="Latitude" field-id="edit-airfield-latitude" required><input id="edit-airfield-latitude" v-model.number="editDraft.latitude" class="form-control" type="number" min="-90" max="90" step="any" required /></FormField>
            <FormField label="Longitude" field-id="edit-airfield-longitude" required><input id="edit-airfield-longitude" v-model.number="editDraft.longitude" class="form-control" type="number" min="-180" max="180" step="any" required /></FormField>
            <FormField label="Elevation (metres above sea level)" field-id="edit-airfield-elevation"
              :error="editFieldErrors.elevationMeters" hint="Optional; enter a negative value for below sea level.">
              <input id="edit-airfield-elevation" v-model="editDraft.elevationMeters" class="form-control"
                type="number" min="-100000" max="100000" step="any" />
            </FormField>
            <fieldset class="form-field form-field-full">
              <legend class="field-label">Flying types</legend>
              <div class="airfield-type-options">
                <label v-for="type in airfieldTypes" :key="type" class="toggle-field">
                  <input v-model="editAirfieldTypes" type="checkbox" :value="type" />
                  {{ humanize(type) }}
                </label>
              </div>
            </fieldset>
            <FormField label="Website URL" field-id="edit-airfield-website" :error="editFieldErrors.websiteUrl"
              hint="Optional absolute HTTP(S) URL.">
              <input id="edit-airfield-website" v-model="editDraft.websiteUrl" class="form-control"
                type="url" maxlength="2048" />
            </FormField>
            <FormField label="MADB ID" field-id="edit-airfield-madb" :error="editFieldErrors.madbId"
              hint="Manually entered identifier; FlightLog does not retrieve MADB data.">
              <input id="edit-airfield-madb" v-model="editDraft.madbId" class="form-control" maxlength="200" />
            </FormField>
            <p v-if="formError" class="form-error form-field-full" role="alert"><CircleAlert :size="16" /> {{ formError }}</p>
            <div class="form-actions form-field-full">
              <button class="button button-secondary" type="button" @click="dismissAirfieldEdit">Cancel</button>
              <button class="button button-primary" type="submit" :disabled="saving || !airfieldDraftChanged">
                <LoaderCircle v-if="saving" class="spin" :size="15" /><Save v-else :size="15" /> Save changes
              </button>
            </div>
          </form>
        </section>
      </div>

      <div v-if="kind !== 'airfields' && canEdit && editing" class="modal-backdrop" @click.self="dismissEdit">
        <section ref="editDialog" class="modal-panel resource-edit-modal" role="dialog" aria-modal="true"
          aria-labelledby="edit-resource-title" @keydown.esc.stop.prevent="dismissEdit"
          @keydown.tab="trapEditFocus">
          <header class="modal-header">
            <div><p class="eyebrow">{{ resourceLabels[kind].eyebrow }} / EDIT</p><h2 id="edit-resource-title">{{ editDialogTitle }}</h2></div>
            <button class="icon-button modal-close" type="button" aria-label="Close form" @click="dismissEdit"><X :size="19" /></button>
          </header>
          <form class="modal-body form-grid" @submit.prevent="saveEdit">
            <template v-if="kind === 'pilots'">
              <FormField label="Name" field-id="edit-pilot-name" required><input id="edit-pilot-name" v-model.trim="editDraft.name" class="form-control" required maxlength="120" /></FormField>
              <FormField label="Registration" field-id="edit-pilot-registration"><input id="edit-pilot-registration" v-model.trim="editDraft.registration" class="form-control" maxlength="40" /></FormField>
              <FormField label="Description" field-id="edit-pilot-description" class="form-field-full"><textarea id="edit-pilot-description" v-model.trim="editDraft.description" class="form-control" maxlength="2000" /></FormField>
              <ModelImageField v-model="editImageFile" input-id="edit-pilot-image" :current-url="recordImageUrl"
                :version="imageVersion" show-reset :busy="saving" @reset="resetImage"
                hint="Optional JPEG or PNG up to 5 MiB. Without an image, the pilot placeholder is shown."
                current-alt="Current pilot image" placeholder-alt="Pilot placeholder image"
                reset-label="Remove custom image" />
            </template>
            <template v-else-if="kind === 'models'">
              <FormField label="Name" field-id="edit-model-name" :error="editFieldErrors.name" required><input id="edit-model-name" v-model.trim="editDraft.name" class="form-control" required maxlength="120" /></FormField>
              <FormField label="Build date" field-id="edit-model-date"><input id="edit-model-date" v-model="editDraft.buildDate" class="form-control" type="date" /></FormField>
              <FormField label="Type" field-id="edit-model-type" required>
                <select id="edit-model-type" v-model="editDraft.type" class="form-control" required>
                  <option v-for="type in modelTypes" :key="type" :value="type">{{ humanize(type) }}</option>
                </select>
              </FormField>
              <FormField label="Status" field-id="edit-model-status" required class="form-field-full">
                <select id="edit-model-status" v-model="editDraft.status" class="form-control">
                  <option v-for="status in modelStatuses" :key="status" :value="status">{{ humanize(status) }}</option>
                </select>
              </FormField>
              <FormField :label="modelSizeLabel(String(editDraft.type) as ModelType | '', { includeUnit: true })" field-id="edit-model-wingspan" :error="editFieldErrors.wingspanMm">
                <input id="edit-model-wingspan" v-model="editDraft.wingspanMm" class="form-control" type="number" min="1" max="2147483647" step="1" />
              </FormField>
              <FormField label="Length (mm)" field-id="edit-model-length" :error="editFieldErrors.lengthMm">
                <input id="edit-model-length" v-model="editDraft.lengthMm" class="form-control" type="number" min="1" max="2147483647" step="1" />
              </FormField>
              <FormField label="Empty weight (g)" field-id="edit-model-weight" :error="editFieldErrors.weightGrams"
                hint="Empty weight must be greater than zero, excludes the battery, and uses an empty fuel tank for IC engines.">
                <input id="edit-model-weight" v-model="editDraft.weightGrams" class="form-control" type="number" min="0" step="any" />
              </FormField>
              <FormField label="Manufacturer" field-id="edit-model-manufacturer" :error="editFieldErrors.manufacturer">
                <input id="edit-model-manufacturer" v-model.trim="editDraft.manufacturer" class="form-control" maxlength="120" />
              </FormField>
              <FormField label="Source URL" field-id="edit-model-source-url" :error="editFieldErrors.sourceUrl">
                <input id="edit-model-source-url" v-model.trim="editDraft.sourceUrl" class="form-control" type="url" maxlength="2048" />
              </FormField>
              <FormField label="Notes" field-id="edit-model-notes" :error="editFieldErrors.notes" class="form-field-full">
                <textarea id="edit-model-notes" v-model.trim="editDraft.notes" class="form-control" maxlength="2000" />
              </FormField>
              <fieldset class="form-field form-field-full guide-fields">
                <legend class="field-label">Optional battery compatibility guide</legend>
                <p class="field-hint">Inclusive bounds for the complete combination. Leave any bound blank for no limit.</p>
                <FormField label="Minimum cells" field-id="edit-model-guide-min-cells" :error="editFieldErrors['batteryCompatibility.minCells']"><input id="edit-model-guide-min-cells" v-model="editDraft.minCells" class="form-control" type="number" min="1" step="1" /></FormField>
                <FormField label="Maximum cells" field-id="edit-model-guide-max-cells" :error="editFieldErrors['batteryCompatibility.maxCells']"><input id="edit-model-guide-max-cells" v-model="editDraft.maxCells" class="form-control" type="number" min="1" step="1" /></FormField>
                <FormField label="Minimum capacity (mAh)" field-id="edit-model-guide-min-capacity" :error="editFieldErrors['batteryCompatibility.minCapacity']"><input id="edit-model-guide-min-capacity" v-model="editDraft.minCapacity" class="form-control" type="number" min="0.01" step="any" /></FormField>
                <FormField label="Maximum capacity (mAh)" field-id="edit-model-guide-max-capacity" :error="editFieldErrors['batteryCompatibility.maxCapacity']"><input id="edit-model-guide-max-capacity" v-model="editDraft.maxCapacity" class="form-control" type="number" min="0.01" step="any" /></FormField>
                <FormField label="Minimum combined weight (g)" field-id="edit-model-guide-min-weight" :error="editFieldErrors['batteryCompatibility.minWeightGrams']"><input id="edit-model-guide-min-weight" v-model="editDraft.minWeightGrams" class="form-control" type="number" min="0" step="any" /></FormField>
                <FormField label="Maximum combined weight (g)" field-id="edit-model-guide-max-weight" :error="editFieldErrors['batteryCompatibility.maxWeightGrams']"><input id="edit-model-guide-max-weight" v-model="editDraft.maxWeightGrams" class="form-control" type="number" min="0" step="any" /></FormField>
              </fieldset>
              <ModelImageField v-model="editImageFile" input-id="edit-model-image" :current-url="recordImageUrl" :version="imageVersion"
                show-reset :busy="saving" @reset="resetImage" />
            </template>
            <template v-else-if="kind === 'batteries'">
              <FormField label="Name" field-id="edit-battery-name" required><input id="edit-battery-name" v-model.trim="editDraft.name" class="form-control" required maxlength="120" /></FormField>
              <FormField label="Cell count" field-id="edit-battery-cells" required><input id="edit-battery-cells" v-model.number="editDraft.cellCount" class="form-control" type="number" min="1" required /></FormField>
              <FormField label="Capacity (mAh)" field-id="edit-battery-capacity" required><input id="edit-battery-capacity" v-model.number="editDraft.capacity" class="form-control" type="number" min="0.01" step="any" required /></FormField>
              <FormField label="Manufacturer" field-id="edit-battery-manufacturer"><input id="edit-battery-manufacturer" v-model.trim="editDraft.manufacturer" class="form-control" /></FormField>
              <FormField label="Battery type" field-id="edit-battery-type"><input id="edit-battery-type" v-model.trim="editDraft.batteryType" class="form-control" /></FormField>
              <FormField label="Continuous discharge (C)" field-id="edit-battery-crating"><input id="edit-battery-crating" v-model="editDraft.cRating" class="form-control" type="number" min="0.01" step="any" /></FormField>
              <FormField label="Charge (C)" field-id="edit-battery-charge-rating"><input id="edit-battery-charge-rating" v-model="editDraft.chargeCRating" class="form-control" type="number" min="0.01" step="any" /></FormField>
              <FormField label="Maximum discharge (C)" field-id="edit-battery-max-rating"><input id="edit-battery-max-rating" v-model="editDraft.maxDischargeCRating" class="form-control" type="number" min="0.01" step="any" /></FormField>
              <FormField label="Lifetime cycles" field-id="edit-battery-cycles"><input id="edit-battery-cycles" v-model="editDraft.cycles" class="form-control" type="number" min="0" max="2147483647" step="1" /></FormField>
              <FormField label="Purchase date" field-id="edit-battery-date"><input id="edit-battery-date" v-model="editDraft.purchaseDate" class="form-control" type="date" /></FormField>
              <FormField label="Weight (grams)" field-id="edit-battery-weight" hint="Optional. Blank means unknown weight." :error="editFieldErrors.weightGrams">
                <input id="edit-battery-weight" v-model="editDraft.weightGrams" class="form-control" type="number" min="0" step="any" />
              </FormField>
            </template>
            <template v-else>
              <FormField label="Takeoff time" field-id="edit-flight-takeoff" required><input id="edit-flight-takeoff" v-model="editDraft.takeoffAt" class="form-control" type="datetime-local" required /></FormField>
              <FormField label="Duration (seconds)" field-id="edit-flight-duration" required><input id="edit-flight-duration" v-model.number="editDraft.durationSeconds" class="form-control" type="number" min="1" required /></FormField>
              <FormField label="Takeoffs and landings" field-id="edit-flight-takeoff-landing-count"
                :error="editFieldErrors.takeoffLandingCount" required>
                <input id="edit-flight-takeoff-landing-count" v-model.number="editDraft.takeoffLandingCount"
                  class="form-control" type="number" min="1" max="2147483647" step="1" required />
              </FormField>
              <FormField label="Incident / event" field-id="edit-flight-event" class="form-field-full"><textarea id="edit-flight-event" v-model.trim="editDraft.event" class="form-control" maxlength="2000" /></FormField>
              <FormField label="Purpose" field-id="edit-flight-purpose" :error="editFieldErrors.purpose">
                <select id="edit-flight-purpose" v-model="editDraft.purpose" class="form-control">
                  <option value="">Not recorded</option>
                  <option value="TRAINING">Training</option>
                  <option value="COMPETITION">Competition</option>
                  <option value="TEST">Test</option>
                  <option value="OTHER">Other</option>
                </select>
              </FormField>
              <FormField label="Weather" field-id="edit-flight-weather" :error="editFieldErrors.weather">
                <input id="edit-flight-weather" v-model="editDraft.weather" class="form-control" maxlength="200" />
              </FormField>
              <FormField label="Temperature (°C)" field-id="edit-flight-temperature"
                :error="editFieldErrors.temperatureCelsius">
                <input id="edit-flight-temperature" v-model="editDraft.temperatureCelsius" class="form-control"
                  type="number" min="-100" max="100" step="any" />
              </FormField>
              <FormField label="Wind speed (km/h)" field-id="edit-flight-wind-speed"
                :error="editFieldErrors.windSpeedKmh">
                <input id="edit-flight-wind-speed" v-model="editDraft.windSpeedKmh" class="form-control"
                  type="number" min="0" step="any" />
              </FormField>
              <FormField label="Wind gust (km/h)" field-id="edit-flight-wind-gust"
                :error="editFieldErrors.windGustKmh">
                <input id="edit-flight-wind-gust" v-model="editDraft.windGustKmh" class="form-control"
                  type="number" min="0" step="any" />
              </FormField>
              <FormField label="Wind direction (°)" field-id="edit-flight-wind-direction"
                :error="editFieldErrors.windDirectionDegrees">
                <input id="edit-flight-wind-direction" v-model="editDraft.windDirectionDegrees" class="form-control"
                  type="number" min="0" max="359" step="1" />
              </FormField>
              <FormField label="Air pressure (hPa)" field-id="edit-flight-air-pressure"
                :error="editFieldErrors.airPressureHpa">
                <input id="edit-flight-air-pressure" v-model="editDraft.airPressureHpa" class="form-control"
                  type="number" min="0" max="1500" step="any" />
              </FormField>
              <FormField label="Humidity (%)" field-id="edit-flight-humidity"
                :error="editFieldErrors.humidityPercent">
                <input id="edit-flight-humidity" v-model="editDraft.humidityPercent" class="form-control"
                  type="number" min="0" max="100" step="any" />
              </FormField>
              <FormField label="Sun duration (seconds)" field-id="edit-flight-sun-duration"
                :error="editFieldErrors.sunDurationSeconds">
                <input id="edit-flight-sun-duration" v-model="editDraft.sunDurationSeconds" class="form-control"
                  type="number" min="0" max="600" step="1" />
              </FormField>
              <FormField label="Weather category" field-id="edit-flight-weather-category"
                :error="editFieldErrors.weatherCategory">
                <select id="edit-flight-weather-category" v-model="editDraft.weatherCategory" class="form-control">
                  <option value="">Not recorded</option>
                  <option value="SUNNY">Sunny</option>
                  <option value="CLOUDY">Cloudy</option>
                  <option value="VERY_CLOUDY">Very cloudy</option>
                  <option value="FOG">Fog</option>
                </select>
              </FormField>
              <div v-if="auth.hasRole('ADMIN', 'PILOT')" class="form-field form-field-full weather-suggestion">
                <button ref="editWeatherSuggestionButton" class="button button-secondary" type="button"
                  :disabled="editWeatherSuggestionPending" :aria-busy="editWeatherSuggestionPending"
                  @click="requestEditWeatherSuggestion">Use weather suggestion</button>
                <p v-if="editWeatherSuggestionMessage" class="field-hint" role="status">
                  {{ editWeatherSuggestionMessage }}
                </p>
                <p v-if="editWeatherSuggestionAlert" class="form-error" role="alert">
                  {{ editWeatherSuggestionAlert }}
                </p>
              </div>
              <FormField label="Energy used (Wh)" field-id="edit-flight-energy-used"
                :error="editFieldErrors.energyUsedWh">
                <input id="edit-flight-energy-used" v-model="editDraft.energyUsedWh" class="form-control"
                  type="number" min="0" step="any" />
              </FormField>
              <FormField label="Fuel used (ml)" field-id="edit-flight-fuel-used" :error="editFieldErrors.fuelUsedMl">
                <input id="edit-flight-fuel-used" v-model="editDraft.fuelUsedMl" class="form-control"
                  type="number" min="0" step="any" />
              </FormField>
              <FormField label="Motor run time (seconds)" field-id="edit-flight-motor-run-time"
                :error="editFieldErrors.motorRunTimeSeconds">
                <input id="edit-flight-motor-run-time" v-model="editDraft.motorRunTimeSeconds" class="form-control"
                  type="number" min="1" max="2147483647" step="1" />
              </FormField>
              <p class="field-hint form-field-full">Saved connection mode: {{ (record as FlightResponse).batteryConnectionMode ? humanize((record as FlightResponse).batteryConnectionMode ?? '') : 'Unspecified (legacy)' }}.</p>
            </template>
            <p v-if="formError" class="form-error form-field-full" role="alert"><CircleAlert :size="16" /> {{ formError }}</p>
            <div class="form-actions form-field-full">
              <button class="button button-secondary" type="button" @click="dismissEdit">Cancel</button>
              <button class="button button-primary" type="submit"
                :disabled="saving || (kind === 'pilots' && !pilotDraftChanged)
                  || (kind === 'flights' && !flightDraftChanged)
                  || (kind === 'models' && !modelDraftChanged) || (kind === 'batteries' && !batteryDraftChanged)">
                <LoaderCircle v-if="saving" class="spin" :size="15" /><Save v-else :size="15" /> Save changes
              </button>
            </div>
          </form>
        </section>
      </div>
    </Teleport>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import {
  Archive, ArrowLeft, ArrowUpRight, BatteryCharging, CircleAlert, CircleHelp, Copy, Drone, ExternalLink,
  Helicopter, Info, LoaderCircle, MessageSquare, Minus, Pencil, Plane, Plus, Save, Trash2, TrendingDown,
  TrendingUp, UserPlus, X,
} from '@lucide/vue'
import AsyncState from '../../components/AsyncState.vue'
import FormField from '../../components/FormField.vue'
import ModelImage from '../../components/ModelImage.vue'
import PaginationBar from '../../components/PaginationBar.vue'
import { ApiError } from '../../api/client'
import type {
  AirfieldRequest, AirfieldResponse, AuditResponse, BatteryResponse, BatteryUpdateRequest, ChargeResponse,
  CommentRequest, CommentResponse, FlightRequest, FlightResponse, MaintenanceRequest, MaintenanceResponse,
  ModelResponse, ModelStatus, ModelType, ModelUpdateRequest, PageResponse, PilotRequest, PilotResponse, UserResponse,
} from '../../api/types'
import { flightlogApi } from '../../services/flightlogApi'
import { useAuthStore } from '../../stores/auth'
import AirfieldMap from './AirfieldMap.vue'
import AirfieldConditionsSection from './AirfieldConditionsSection.vue'
import { isMapLatitude, type MapCenter, type MapPoint } from './airfieldMapGeometry'
import { fetchAllPages } from './resourcePaging'
import {
  cellResistanceValues, createCellResistanceDraft, createCellVoltageDraft, validateCellResistances,
  validateCellVoltages,
} from '../batteries/chargeDraft'
import BatteryHealthChart from '../batteries/BatteryHealthChart.vue'
import {
  BATTERY_HEALTH_CHART_TITLES as BATTERY_HEALTH_TITLES,
  batteryHealthScoreSeries,
  batteryHealthScoreText,
  batteryHealthStatusClass,
  batteryHealthStatusText,
  batteryHealthTrendKey,
  batteryHealthTrendLabel,
  isBatteryHealthKnown,
  perCellResistanceSeries,
  perCellVoltageDeviationSeries,
  type BatteryHealthBattery,
} from '../batteries/batteryHealth'
import MaintenanceHistoryItem from '../maintenance/MaintenanceHistoryItem.vue'
import AttachmentSection from '../attachments/AttachmentSection.vue'
import ModelImageField from './ModelImageField.vue'
import ResourceStatisticsSection from './ResourceStatisticsSection.vue'
import { formatDuration, formatIsoDate } from '../statistics/flightStatistics'
import { applyWeatherSuggestion, useWeatherSuggestion, type WeatherSuggestionDraft } from '../flights/weatherSuggestion'
import { modelSizeLabel } from './modelSizeLabel'
import { resourceLabels, type ResourceKind } from './resourceTypes'

type DetailRecord = PilotResponse | ModelResponse | AirfieldResponse | FlightResponse | BatteryResponse

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const kind = computed(() => (route.meta.resource ?? 'pilots') as ResourceKind)
const id = computed(() => Number(route.params.id))
const record = ref<DetailRecord | null>(null)
const busy = ref(true)
const error = ref('')
const saving = ref(false)
const editing = ref(false)
const editTrigger = ref<HTMLButtonElement | null>(null)
const copyTooltipOpen = ref(false)
const deleteTrigger = ref<HTMLButtonElement | null>(null)
const deleteDialog = ref<HTMLElement | null>(null)
const deleteCancelButton = ref<HTMLButtonElement | null>(null)
const deleteDialogOpen = ref(false)
const deleteBusy = ref(false)
const deleteError = ref('')
const editDialog = ref<HTMLElement | null>(null)
const editWeatherSuggestionButton = ref<HTMLButtonElement | null>(null)
const {
  pending: editWeatherSuggestionPending,
  message: editWeatherSuggestionMessage,
  alertMessage: editWeatherSuggestionAlert,
  request: requestEditWeatherSuggestionRequest,
  invalidate: invalidateEditWeatherSuggestion,
} = useWeatherSuggestion()
const airfieldEditDialog = ref<HTMLElement | null>(null)
const editTooltipOpen = ref(false)
const websiteTooltipOpen = ref(false)
const aeroclubOpen = ref(false)
const aeroclubPinned = ref(false)
const aeroclubPointerInside = ref(false)
const aeroclubFocusInside = ref(false)
let aeroclubSuppressFocusOpen = false
const aeroclubControl = ref<HTMLElement | null>(null)
const aeroclubTrigger = ref<HTMLButtonElement | null>(null)
const formError = ref('')
const maintenanceError = ref('')
const chargeError = ref('')
const commentError = ref('')
const shareError = ref('')
const sharesLoadError = ref('')
const commentText = ref('')
const relatedBusy = ref(false)
const maintenanceBusy = ref(false)
const commentsBusy = ref(false)
const auditBusy = ref(false)
const relatedPage = ref(0)
const commentPage = ref(0)
const auditPage = ref(0)
const relatedFlights = ref<PageResponse<FlightResponse> | null>(null)
const maintenanceEntries = ref<MaintenanceResponse[]>([])
const maintenancePageData = ref<PageResponse<MaintenanceResponse> | null>(null)
const maintenancePage = ref(0)
const charges = ref<ChargeResponse[]>([])
const chargeBusy = ref(false)
const chargePageData = ref<PageResponse<ChargeResponse> | null>(null)
const batteryHealthCharges = ref<ChargeResponse[]>([])
const batteryHealthBusy = ref(false)
const batteryHealthError = ref('')
const comments = ref<PageResponse<CommentResponse> | null>(null)
const audit = ref<PageResponse<AuditResponse> | null>(null)
const pilots = ref<PilotResponse[]>([])
const models = ref<ModelResponse[]>([])
const batteries = ref<BatteryResponse[]>([])
const airfields = ref<AirfieldResponse[]>([])
const users = ref<UserResponse[]>([])
const shares = ref<import('../../services/flightlogApi').AirfieldShareResponse[]>([])
const sharesBusy = ref(false)
const shareBusy = ref(false)
const sharePilotId = ref(0)
const sharePilotSelect = ref<HTMLSelectElement | null>(null)
const pilotNames = ref(new Map<number, string>())
const modelNames = ref(new Map<number, string>())
const airfieldNames = ref(new Map<number, string>())
const userNames = ref(new Map<number, string>())
const newManagerId = ref(0)
const maintenanceOpen = ref(false)
const chargeOpen = ref(false)
const chargeTrigger = ref<HTMLButtonElement | null>(null)
const chargePage = ref(0)
const correction = ref<{ id: number; date: string; testEntry: boolean } | null>(null)
const editDraft = reactive<Record<string, string | number>>({})
type AirfieldType = NonNullable<AirfieldResponse['types']>[number]
const airfieldTypes: AirfieldType[] = ['CONVENTIONAL', 'SLOPE_SOARING', 'WATER_FLYING', 'HELIPAD', 'INDOOR', 'OTHER']
const editAirfieldTypes = ref<AirfieldType[]>([])
const airfieldOwnerDraft = ref<number | null>(null)
const airfieldVisibilityDraft = ref<'PRIVATE' | 'PUBLIC'>('PUBLIC')
const editFieldErrors = reactive<Record<string, string>>({})
const maintenanceDraft = reactive({ date: new Date().toISOString().slice(0, 10), testEntry: false })
const chargeDraft = reactive({ chargedAt: toLocalInput(new Date()), capacityCharged: 0,
  cellVoltages: [] as string[], cellResistances: [] as string[] })
const chargeErrors = reactive<Record<string, string>>({})
const modelStatuses: ModelStatus[] = ['BUILDING', 'READY', 'MAINTENANCE_NEEDED', 'CRASHED', 'RETIRED']
const modelTypes: ModelType[] = ['PLANE', 'HELICOPTER', 'DRONE', 'OTHER']
const modelTypeIcons = { PLANE: Plane, HELICOPTER: Helicopter, DRONE: Drone, OTHER: CircleHelp }
const imageVersion = ref(0)
const recordImageUrl = computed(() => kind.value === 'models' ? (record.value as ModelResponse | null)?.imageUrl
  : kind.value === 'pilots' ? (record.value as PilotResponse | null)?.imageUrl : undefined)
const associationOpen = ref(false)
const associationLoading = ref(false)
const associationBusy = ref(false)
const associationError = ref('')
const stagedPilotIds = ref<number[]>([])
const associationTrigger = ref<HTMLButtonElement | null>(null)
let associationOperation = 0
let saveOperation = 0
let loadOperation = 0
let visitGeneration = 0
let batteryHealthLoadGeneration = 0
const duplicatePilotNames = computed(() => {
  const names = pilots.value.map((pilot) => pilot.name ?? '')
  return new Set(names).size !== names.length
})
const pilotDraftChanged = computed(() => {
  const pilot = record.value as PilotResponse | null
  if (kind.value !== 'pilots' || !pilot) return false
  return String(editDraft.name ?? '') !== (pilot.name ?? '')
    || String(editDraft.registration ?? '').trim() !== (pilot.registration ?? '')
    || String(editDraft.description ?? '').trim() !== (pilot.description ?? '')
    || editImageFile.value !== null
})
const modelDraftChanged = computed(() => {
  const model = record.value as ModelResponse | null
  if (kind.value !== 'models' || !model) return false
  const guide = model.batteryCompatibility
  return String(editDraft.name ?? '') !== (model.name ?? '')
    || String(editDraft.buildDate ?? '') !== (model.buildDate ?? '')
    || String(editDraft.status ?? '') !== (model.status ?? '')
    || String(editDraft.type ?? '') !== (model.type ?? '')
    || nullableDraftNumber(editDraft.minCells) !== (guide?.minCells ?? null)
    || nullableDraftNumber(editDraft.maxCells) !== (guide?.maxCells ?? null)
    || nullableDraftNumber(editDraft.minCapacity) !== (guide?.minCapacity ?? null)
    || nullableDraftNumber(editDraft.maxCapacity) !== (guide?.maxCapacity ?? null)
    || nullableDraftNumber(editDraft.minWeightGrams) !== (guide?.minWeightGrams ?? null)
    || nullableDraftNumber(editDraft.maxWeightGrams) !== (guide?.maxWeightGrams ?? null)
    || nullableDraftNumber(editDraft.wingspanMm) !== (model.wingspanMm ?? null)
    || nullableDraftNumber(editDraft.lengthMm) !== (model.lengthMm ?? null)
    || nullableDraftNumber(editDraft.weightGrams) !== (model.weightGrams ?? null)
    || String(editDraft.manufacturer ?? '').trim() !== (model.manufacturer ?? '')
    || String(editDraft.sourceUrl ?? '').trim() !== (model.sourceUrl ?? '')
    || String(editDraft.notes ?? '').trim() !== (model.notes ?? '')
    || editImageFile.value !== null
})
const batteryDraftChanged = computed(() => {
  const battery = record.value as BatteryResponse | null
  if (kind.value !== 'batteries' || !battery) return false
  return String(editDraft.name ?? '') !== (battery.name ?? '')
    || Number(editDraft.cellCount) !== battery.cellCount
    || Number(editDraft.capacity) !== Number(battery.capacity)
    || nullableDraftNumber(editDraft.cRating) !== (battery.cRating ?? null)
    || nullableDraftNumber(editDraft.chargeCRating) !== (battery.chargeCRating ?? null)
    || nullableDraftNumber(editDraft.maxDischargeCRating) !== (battery.maxDischargeCRating ?? null)
    || nullableDraftNumber(editDraft.cycles) !== (battery.cycles ?? null)
    || String(editDraft.manufacturer ?? '').trim() !== (battery.manufacturer ?? '')
    || String(editDraft.batteryType ?? '').trim() !== (battery.batteryType ?? '')
    || String(editDraft.purchaseDate ?? '') !== (battery.purchaseDate ?? '')
    || nullableDraftNumber(editDraft.weightGrams) !== (battery.weightGrams ?? null)
})
const airfieldDraftChanged = computed(() => {
  const airfield = record.value as AirfieldResponse | null
  if (kind.value !== 'airfields' || !airfield) return false
  const originalTypes = [...(airfield.types ?? [])].sort()
  const draftTypes = [...editAirfieldTypes.value].sort()
  return String(editDraft.name ?? '') !== airfield.name
    || Number(editDraft.latitude) !== airfield.latitude
    || Number(editDraft.longitude) !== airfield.longitude
    || nullableDraftNumber(editDraft.elevationMeters) !== (airfield.elevationMeters ?? null)
    || originalTypes.join('|') !== draftTypes.join('|')
    || String(editDraft.websiteUrl ?? '').trim() !== (airfield.websiteUrl ?? '')
    || String(editDraft.madbId ?? '').trim() !== (airfield.madbId ?? '')
    || airfieldVisibilityDraft.value !== (airfield.visibility ?? 'PUBLIC')
    || auth.hasRole('ADMIN') && airfieldOwnerDraft.value !== (airfield.ownerPilotId ?? null)
})
const missingAssociatedPilotNames = computed(() => {
  const item = record.value as ModelResponse | BatteryResponse | null
  const availableIds = new Set(pilots.value.map((pilot) => pilot.id))
  return (item?.pilots ?? []).filter((pilot) => !availableIds.has(pilot.id)).map((pilot) => pilot.name)
})

watch(chargeOpen, (open) => {
  if (!open) return
  chargeDraft.chargedAt = toLocalInput(new Date())
  chargeDraft.capacityCharged = 0
  chargeDraft.cellVoltages = createCellVoltageDraft(batteryCellCount.value)
  chargeDraft.cellResistances = createCellResistanceDraft(batteryCellCount.value)
  Object.keys(chargeErrors).forEach((key) => delete chargeErrors[key])
})

const editDialogTitle = computed(() => {
  const titles: Record<ResourceKind, string> = {
    pilots: 'Edit pilot', models: 'Edit model', airfields: 'Edit airfield',
    batteries: 'Edit battery', flights: 'Edit flight',
  }
  return titles[kind.value]
})
const title = computed(() => {
  const item = record.value as Record<string, unknown> | null
  if (!item) return 'Record'
  if (kind.value === 'airfields' && item.name == null) {
    return `Flight ${String(item.id).padStart(4, '0')}`
  }
  if (kind.value === 'flights') return String(item.name ?? 'Flight')
  const fallbacks: Record<ResourceKind, string> = {
    pilots: 'Unnamed pilot', models: 'Unnamed model', airfields: 'Unnamed airfield',
    batteries: 'Unnamed battery', flights: 'Flight',
  }
  return String(item.name ?? fallbacks[kind.value])
})
const recordStatus = computed(() => {
  const item = record.value as Record<string, unknown> | null
  return typeof item?.status === 'string' ? item.status : ''
})
const batteryCellCount = computed(() => {
  const item = record.value as BatteryResponse | null
  return item?.cellCount ?? 0
})
const subtitle = computed(() => {
  const item = record.value as Record<string, unknown> | null
  if (!item) return ''
  if (kind.value === 'pilots') return String(item.description || 'Pilot profile and assigned club managers.')
  if (kind.value === 'models') {
    const names = (item as ModelResponse).pilots?.map((pilot) => pilot.name) ?? []
    return `Associated with ${names.join(', ')}`
  }
  if (kind.value === 'airfields') return 'Airfield coordinates'
  if (kind.value === 'batteries') {
    const count = chargePageData.value?.totalElements
    return `Battery pack · ${item.cellCount} cells · ${count ?? 'Unknown'} recorded charge ${count === 1 ? 'entry' : 'entries'}`
  }
  return `${formatDate(item.takeoffAt as string)} · ${formatDuration(item.durationSeconds as number)}`
})
const canManage = computed(() => {
  if (auth.hasRole('ADMIN')) return true
  if (!auth.hasRole('PILOT') || !record.value) return false
  const managedIds = kind.value === 'models'
    ? ((record.value as ModelResponse).pilots ?? []).map((pilot) => pilot.id)
    : kind.value === 'batteries'
      ? ((record.value as BatteryResponse).pilots ?? []).map((pilot) => pilot.id)
      : [kind.value === 'pilots' ? Number(record.value.id) : Number((record.value as { pilotId?: number }).pilotId)]
  return pilots.value.some((pilot) => managedIds.includes(pilot.id ?? -1)
    && pilot.managerIds?.includes(auth.session?.userId ?? -1))
})
const canEdit = computed(() => {
  if (kind.value === 'flights') return auth.hasRole('ADMIN') || canManage.value
  if (kind.value === 'airfields') {
    const field = record.value as AirfieldResponse | null
    return field?.canEdit ?? auth.hasRole('ADMIN')
  }
  return canManage.value
})
const showManagePanel = computed(() => {
  if (kind.value === 'models') return canEdit.value
  if (kind.value === 'pilots') return canEdit.value && auth.hasRole('ADMIN')
  if (kind.value === 'batteries') return canEdit.value && (recordStatus.value === 'ACTIVE' || auth.hasRole('ADMIN'))
  return false
})
const editImageFile = ref<File | null>(null)
const flightDraftChanged = computed(() => {
  const flight = record.value as FlightResponse | null
  if (kind.value !== 'flights' || !flight) return false
  const originalTakeoff = flight.takeoffAt ? toLocalInput(new Date(flight.takeoffAt)) : ''
  return String(editDraft.takeoffAt ?? '') !== originalTakeoff
    || Number(editDraft.durationSeconds) !== flight.durationSeconds
    || Number(editDraft.takeoffLandingCount) !== flight.takeoffLandingCount
    || String(editDraft.event ?? '') !== (flight.event ?? '')
    || String(editDraft.purpose ?? '') !== (flight.purpose ?? '')
    || String(editDraft.weather ?? '').trim() !== (flight.weather ?? '')
    || nullableDraftNumber(editDraft.temperatureCelsius) !== (flight.temperatureCelsius ?? null)
    || nullableDraftNumber(editDraft.windSpeedKmh) !== (flight.windSpeedKmh ?? null)
    || nullableDraftNumber(editDraft.windGustKmh) !== (flight.windGustKmh ?? null)
    || nullableDraftNumber(editDraft.windDirectionDegrees) !== (flight.windDirectionDegrees ?? null)
    || nullableDraftNumber(editDraft.airPressureHpa) !== (flight.airPressureHpa ?? null)
    || nullableDraftNumber(editDraft.humidityPercent) !== (flight.humidityPercent ?? null)
    || nullableDraftNumber(editDraft.sunDurationSeconds) !== (flight.sunDurationSeconds ?? null)
    || String(editDraft.weatherCategory ?? '') !== (flight.weatherCategory ?? '')
    || nullableDraftNumber(editDraft.energyUsedWh) !== (flight.energyUsedWh ?? null)
    || nullableDraftNumber(editDraft.fuelUsedMl) !== (flight.fuelUsedMl ?? null)
    || nullableDraftNumber(editDraft.motorRunTimeSeconds) !== (flight.motorRunTimeSeconds ?? null)
})
const pilotManagers = computed(() => (record.value as PilotResponse | null)?.managerIds ?? [])
const availableUsers = computed(() => users.value.filter((user) => user.role === 'PILOT' && !pilotManagers.value.includes(user.id ?? -1)))
const batteryPilotLabel = computed(() => {
  const pilots = (record.value as BatteryResponse | null)?.pilots ?? []
  return pilots.map((pilot) => pilot.name).join(', ') || 'Unnamed pilot'
})
const batteryCellsValue = computed(() => String((record.value as BatteryResponse | null)?.cellCount ?? ''))
const batteryCapacityValue = computed(() => {
  const capacity = (record.value as BatteryResponse | null)?.capacity
  return capacity == null ? 'Unknown' : `${capacity} mAh`
})
const batteryTypeLabel = computed(() => (record.value as BatteryResponse | null)?.batteryType || 'Unknown')
const batteryStatusLabel = computed(() => humanize(recordStatus.value))
const modelTypeValue = computed<ModelType>(() => {
  const type = (record.value as ModelResponse | null)?.type
  return modelTypes.includes(type as ModelType) ? (type as ModelType) : 'OTHER'
})
const modelTypeIcon = computed(() => modelTypeIcons[modelTypeValue.value])
const modelTypeLabel = computed(() => humanize(modelTypeValue.value))
const modelSizeFieldLabel = computed(() => modelSizeLabel(modelTypeValue.value))
const modelSizeValue = computed(() => {
  const model = record.value as ModelResponse | null
  return model?.wingspanMm == null ? 'Not recorded' : `${model.wingspanMm} mm`
})
const modelStatusLabel = computed(() => humanize(recordStatus.value))
const modelBuildDateLabel = computed(() => (record.value as ModelResponse | null)?.buildDate || 'Not recorded')
const modelManufacturerLabel = computed(() => (record.value as ModelResponse | null)?.manufacturer ?? 'Not recorded')
function batteryCRatingLabel(value: number | null | undefined): string {
  return value == null ? 'Unknown' : `${value} C`
}
const batteryCRatingsValue = computed(() => {
  const item = record.value as BatteryResponse | null
  return [
    `Continuous discharge: ${batteryCRatingLabel(item?.cRating)}`,
    `Charge: ${batteryCRatingLabel(item?.chargeCRating)}`,
    `Maximum discharge: ${batteryCRatingLabel(item?.maxDischargeCRating)}`,
  ].join(' · ')
})
const batteryHealthBattery = computed<BatteryHealthBattery | null>(() => {
  const item = record.value as BatteryResponse | null
  if (kind.value !== 'batteries' || !item) return null
  return {
    id: item.id,
    name: item.name,
    cellCount: item.cellCount,
    capacity: item.capacity,
    cycles: item.cycles,
    status: item.status,
    pilots: item.pilots,
    charges: batteryHealthCharges.value,
  }
})
const perCellResistanceCharts = computed(() => (batteryHealthBattery.value
  ? perCellResistanceSeries(batteryHealthBattery.value)
  : []))
const perCellVoltageDeviationCharts = computed(() => (batteryHealthBattery.value
  ? perCellVoltageDeviationSeries(batteryHealthBattery.value)
  : []))
const batteryHealthScoreCharts = computed(() => (batteryHealthBattery.value
  ? batteryHealthScoreSeries([batteryHealthBattery.value])
  : []))
interface DetailField {
  label: string
  value: string
  health?: unknown
  href?: string
}
const detailFields = computed<DetailField[]>(() => {
  const item = record.value as Record<string, unknown> | null
  if (!item) return []
  const modelItem = item as ModelResponse
  const flightItem = item as FlightResponse
  const sourceUrlHref = safeSourceUrl(modelItem.sourceUrl)
  const values: Record<Exclude<ResourceKind, 'batteries'>, Array<[string, unknown, string?]>> = {
    pilots: [['Registration', item.registration || 'Not registered'], ['Assigned managers', pilotManagers.value.length],
      ['Recorded flights', item.flightCount], ['Total flight time', formatDuration(item.totalDurationSeconds as number)]],
    models: [['Pilots', (modelItem.pilots ?? []).map((pilot) => pilot.name).join(', ')],
      ['Battery guide', guideSummary(modelItem.batteryCompatibility)],
      ['Length', modelItem.lengthMm == null ? 'Not recorded' : `${modelItem.lengthMm} mm`],
      ['Empty weight', modelItem.weightGrams == null ? 'Not recorded' : `${modelItem.weightGrams} g`],
      ['Source URL', modelItem.sourceUrl ?? 'Not recorded', sourceUrlHref || undefined],
      ['Notes', modelItem.notes ?? 'Not recorded'],
      ['Recorded flights', modelItem.flightCount],
      ['Total flight time', formatDuration(modelItem.totalDurationSeconds)]],
    airfields: [['Coordinates', `${item.latitude}, ${item.longitude}`],
      ['Elevation', item.elevationMeters == null ? 'Not recorded' : `${item.elevationMeters} m above sea level`],
      ['Flying types', ((item as AirfieldResponse).types ?? []).map(humanize).join(', ') || 'Not recorded'],
      ['Recorded flights', (item as AirfieldResponse).flightCount],
      ['Last flight', formatIsoDate((item as AirfieldResponse).lastFlightDate ?? null)]],
    flights: [
      ['Pilot', pilotNames.value.get(Number(item.pilotId)) ?? 'Unnamed pilot'],
      ['Model', modelNames.value.get(Number(item.modelId)) ?? 'Unnamed model'],
      ['Airfield', item.airfieldId == null ? 'Hidden airfield'
        : airfieldNames.value.get(Number(item.airfieldId)) ?? 'Unnamed airfield'],
      ['Takeoff', formatDate(item.takeoffAt as string)],
      ['Duration', formatDuration(item.durationSeconds as number)],
      ['Takeoffs and landings', `${item.takeoffLandingCount} each`],
      ['Batteries', Array.isArray(item.batteryIds) ? `${item.batteryIds.length} packs` : '—'],
      ['Connection mode', flightItem.batteryConnectionMode ?? 'Unspecified (legacy)'],
      ['Event', item.event || 'None'],
      ['Purpose', flightItem.purpose ? humanize(flightItem.purpose) : '—'],
      ['Weather', flightItem.weather || '—'],
      ['Temperature', formattedUnit(flightItem.temperatureCelsius, '°C')],
      ['Wind speed', formattedUnit(flightItem.windSpeedKmh, 'km/h')],
      ['Wind gust', formattedUnit(flightItem.windGustKmh, 'km/h')],
      ['Wind direction', formattedDegrees(flightItem.windDirectionDegrees)],
      ['Air pressure', formattedUnit(flightItem.airPressureHpa, 'hPa')],
      ['Humidity', formattedUnit(flightItem.humidityPercent, '%')],
      ['Sun duration', formattedUnit(flightItem.sunDurationSeconds, 's')],
      ['Weather category', weatherCategoryLabel(flightItem.weatherCategory)],
      ['Energy used', formattedUnit(flightItem.energyUsedWh, 'Wh')],
      ['Fuel used', formattedUnit(flightItem.fuelUsedMl, 'ml')],
      ['Motor run time', formatDuration(flightItem.motorRunTimeSeconds)],
    ],
  }
  if (kind.value === 'batteries') {
    const batteryItem = record.value as BatteryResponse
    return [
      { label: 'Manufacturer', value: String(batteryItem.manufacturer ?? 'Unknown') },
      { label: 'C-ratings', value: batteryCRatingsValue.value },
      { label: 'Lifetime cycles', value: String(batteryItem.cycles ?? 'Unknown') },
      { label: 'Health', value: '', health: batteryItem.health ?? null },
      { label: 'Recorded charge entries', value: String(chargePageData.value?.totalElements ?? 'Unknown') },
      { label: 'Weight', value: batteryItem.weightGrams == null ? 'Unknown' : `${batteryItem.weightGrams} g` },
      { label: 'Purchase date', value: String(batteryItem.purchaseDate ?? 'Unknown') },
    ]
  }
  return values[kind.value as Exclude<ResourceKind, 'batteries'>]
    .map(([label, value, href]) => href
      ? { label, value: String(value ?? '—'), href }
      : { label, value: String(value ?? '—') })
})
const airfieldMadbId = computed(() => (record.value as AirfieldResponse | null)?.madbId ?? '')
const aeroclub = computed(() => (record.value as AirfieldResponse | null)?.aeroclub ?? null)
const safeOdaLink = computed(() => safeExternalUrl(aeroclub.value?.odaLink))
const safeHomepage = computed(() => safeExternalUrl(aeroclub.value?.homepage))
const safeWebsiteUrl = computed(() => safeExternalUrl((record.value as AirfieldResponse | null)?.websiteUrl))
const airfieldOwnerLabel = computed(() => {
  const field = record.value as AirfieldResponse | null
  if (!field) return ''
  if (field.ownerPilotId == null) return 'ADMIN only'
  return pilotNames.value.get(Number(field.ownerPilotId)) ?? `Pilot profile #${field.ownerPilotId}`
})
const airfieldVisibilityLabel = computed(() =>
  humanize((record.value as AirfieldResponse | null)?.visibility ?? 'PUBLIC'))
const airfieldIdLabel = computed(() => String((record.value as AirfieldResponse | null)?.id ?? ''))
const madbHref = computed(() => {
  const identifier = airfieldMadbId.value.trim()
  const madbId = canonicalMadbId(identifier)
  return madbId ? `https://ma-db.com/airfield/${madbId}` : ''
})
const detailAirfieldMapPoints = computed<MapPoint[]>(() => {
  const field = record.value as AirfieldResponse | null
  if (kind.value !== 'airfields' || !field || !isMapLatitude(field.latitude)) return []
  return [{ id: field.id, name: field.name, latitude: field.latitude, longitude: field.longitude }]
})
const detailMapCenter = computed<MapCenter>(() => {
  const field = record.value as AirfieldResponse | null
  return kind.value === 'airfields' && field && isMapLatitude(field.latitude)
    ? { latitude: field.latitude, longitude: field.longitude }
    : { latitude: 20, longitude: 0 }
})

function toLocalInput(date: Date): string {
  return new Date(date.getTime() - date.getTimezoneOffset() * 60_000).toISOString().slice(0, 16)
}

function formatDate(value?: string): string {
  if (!value) return 'Not recorded'
  const date = new Date(value)
  return Number.isNaN(date.valueOf()) ? value : new Intl.DateTimeFormat('en', { dateStyle: 'medium', timeStyle: value.includes('T') ? 'short' : undefined }).format(date)
}

function nullableDraftNumber(value: string | number | undefined): number | null {
  return value == null || value === '' ? null : Number(value)
}

function decimalDraftText(value: unknown): string {
  return value == null ? '' : String(value)
}

function formattedUnit(value: unknown, unit: string): string {
  return value == null ? '—' : `${value} ${unit}`
}

function formattedDegrees(value: unknown): string {
  return value == null ? '—' : `${value}°`
}

function humanize(value?: string): string {
  return (value ?? 'Unknown event').replaceAll('_', ' ').toLowerCase().replace(/(^| )\w/g, (letter) => letter.toUpperCase())
}

const weatherCategoryLabels: Record<string, string> = {
  SUNNY: 'Sunny', CLOUDY: 'Cloudy', VERY_CLOUDY: 'Very cloudy', FOG: 'Fog',
}

function weatherCategoryLabel(value?: string | null): string {
  return value ? weatherCategoryLabels[value] ?? humanize(value) : '—'
}

function safeExternalUrl(value: unknown): string {
  if (typeof value !== 'string' || value.trim() === '') return ''
  try {
    const url = new URL(value.trim())
    return (url.protocol === 'http:' || url.protocol === 'https:')
      && !url.username && !url.password ? url.href : ''
  } catch {
    return ''
  }
}

function safeSourceUrl(value: unknown): string {
  if (typeof value !== 'string' || value.trim() === '') return ''
  try {
    const url = new URL(value.trim())
    return (url.protocol === 'http:' || url.protocol === 'https:')
      && !url.username && !url.password ? value.trim() : ''
  } catch {
    return ''
  }
}

function canonicalMadbId(value: string): string {
  if (/^[0-9]+$/.test(value)) return value
  const name = /^([A-Z]{2})([0-9]+)$/.exec(value)
  if (name) return name[2]
  const url = /^https:\/\/ma-db\.com\/airfield\/([0-9]+)$/.exec(value)
  return url?.[1] ?? ''
}

function handleAeroclubPointerEnter(): void {
  aeroclubPointerInside.value = true
  aeroclubOpen.value = true
}

function handleAeroclubFocusIn(): void {
  aeroclubFocusInside.value = true
  if (aeroclubSuppressFocusOpen) return
  aeroclubOpen.value = true
}

function toggleAeroclub(): void {
  if (aeroclubOpen.value && aeroclubPinned.value) {
    closeAeroclub()
    return
  }
  aeroclubOpen.value = true
  aeroclubPinned.value = true
}

function closeAeroclub(): void {
  aeroclubOpen.value = false
  aeroclubPinned.value = false
}

function maybeCloseAeroclub(): void {
  if (aeroclubOpen.value && !aeroclubPointerInside.value && !aeroclubFocusInside.value) closeAeroclub()
}

function handleAeroclubFocusOut(event: FocusEvent): void {
  const next = event.relatedTarget as Node | null
  if (next && aeroclubControl.value?.contains(next)) return
  aeroclubFocusInside.value = false
  maybeCloseAeroclub()
}

function handleAeroclubPointerLeave(event: MouseEvent): void {
  const next = event.relatedTarget as Node | null
  if (next && aeroclubControl.value?.contains(next)) return
  aeroclubPointerInside.value = false
  maybeCloseAeroclub()
}

function closeAeroclubFromEscape(): void {
  if (!aeroclubOpen.value) return
  aeroclubSuppressFocusOpen = true
  aeroclubTrigger.value?.focus()
  aeroclubSuppressFocusOpen = false
  closeAeroclub()
}

function handleAeroclubDocumentKeydown(event: KeyboardEvent): void {
  if (event.key !== 'Escape' || !aeroclubOpen.value) return
  event.preventDefault()
  closeAeroclubFromEscape()
}

function guideSummary(guide: ModelResponse['batteryCompatibility']): string {
  if (!guide) return 'No guide'
  const bounds = [
    guide.minCells != null || guide.maxCells != null
      ? `${guide.minCells ?? '—'}–${guide.maxCells ?? '—'} cells` : '',
    guide.minCapacity != null || guide.maxCapacity != null
      ? `${guide.minCapacity ?? '—'}–${guide.maxCapacity ?? '—'} mAh` : '',
    guide.minWeightGrams != null || guide.maxWeightGrams != null
      ? `${guide.minWeightGrams ?? '—'}–${guide.maxWeightGrams ?? '—'} g` : '',
  ].filter(Boolean)
  return bounds.length ? bounds.join('; ') : 'No guide'
}

function statusClass(value: string): string {
  if (value === 'RETIRED' || value === 'CRASHED') return 'status-danger'
  if (value === 'MAINTENANCE_NEEDED' || value === 'BUILDING') return 'status-warning'
  return value === 'READY' || value === 'ACTIVE' ? '' : 'status-neutral'
}

async function openAssociationEditor(): Promise<void> {
  const recordId = id.value
  const resourceKind = kind.value
  const item = record.value as ModelResponse | BatteryResponse | null
  if (!item || !auth.hasRole('ADMIN') || (resourceKind !== 'models' && resourceKind !== 'batteries')) return
  const operation = ++associationOperation
  const isCurrentOperation = () => associationOperation === operation
    && id.value === recordId && kind.value === resourceKind
  associationLoading.value = true
  associationError.value = ''
  associationOpen.value = true
  try {
    const allPilots = await fetchAllPages((page) => flightlogApi.pilots.list(page))
    if (!isCurrentOperation()) return
    pilots.value = allPilots
    stagedPilotIds.value = (item.pilots ?? []).map((pilot) => pilot.id)
  } catch (cause) {
    if (isCurrentOperation()) {
      associationError.value = cause instanceof ApiError ? cause.message : 'Could not load all pilot profiles.'
    }
  } finally {
    if (isCurrentOperation()) associationLoading.value = false
  }
}

async function cancelAssociationEditor(): Promise<void> {
  if (associationBusy.value) return
  associationOperation++
  associationLoading.value = false
  associationOpen.value = false
  associationError.value = ''
  await nextTick()
  associationTrigger.value?.focus()
}

async function saveAssociations(): Promise<void> {
  const recordId = id.value
  const resourceKind = kind.value
  const item = record.value as ModelResponse | BatteryResponse | null
  if (!item || stagedPilotIds.value.length === 0 || duplicatePilotNames.value
      || missingAssociatedPilotNames.value.length > 0
      || (resourceKind !== 'models' && resourceKind !== 'batteries')) return
  const operation = ++associationOperation
  const isCurrentOperation = () => associationOperation === operation
    && id.value === recordId && kind.value === resourceKind
  associationBusy.value = true
  associationError.value = ''
  const originalIds = (item.pilots ?? []).map((pilot) => pilot.id)
  const desiredIds = [...new Set(stagedPilotIds.value)]
  const addPilot = (pilotId: number) => resourceKind === 'models'
    ? flightlogApi.models.addPilot(recordId, { pilotId })
    : flightlogApi.batteries.addPilot(recordId, { pilotId })
  const removePilot = (pilotId: number) => resourceKind === 'models'
    ? flightlogApi.models.removePilot(recordId, pilotId)
    : flightlogApi.batteries.removePilot(recordId, pilotId)
  const readAuthoritative = () => resourceKind === 'models'
    ? flightlogApi.models.get(recordId)
    : flightlogApi.batteries.get(recordId)
  try {
    for (const pilotId of desiredIds.filter((candidate) => !originalIds.includes(candidate))) {
      await addPilot(pilotId)
      if (!isCurrentOperation()) return
    }
    for (const pilotId of originalIds.filter((candidate) => !desiredIds.includes(candidate))) {
      await removePilot(pilotId)
      if (!isCurrentOperation()) return
    }
    if (!isCurrentOperation()) return
    associationOpen.value = false
    await load()
    if (!isCurrentOperation()) return
    await nextTick()
    if (isCurrentOperation()) associationTrigger.value?.focus()
  } catch (cause) {
    if (!isCurrentOperation()) return
    associationError.value = cause instanceof ApiError ? cause.message : 'Unable to update pilot associations.'
    try {
      const authoritative = await readAuthoritative()
      if (!isCurrentOperation()) return
      record.value = authoritative
    } catch {
      if (!isCurrentOperation()) return
      associationError.value += ' The authoritative record state could not be refreshed.'
    }
  } finally {
    if (isCurrentOperation()) associationBusy.value = false
  }
}

async function load(): Promise<void> {
  const recordId = id.value
  const resourceKind = kind.value
  const operation = ++loadOperation
  const isCurrentLoad = () => isCurrentRecord(recordId, resourceKind, operation)
  busy.value = true
  error.value = ''
  if (resourceKind === 'batteries') {
    chargePageData.value = null
    charges.value = []
  }
  try {
    const detail = resourceKind === 'pilots' ? await flightlogApi.pilots.get(recordId)
      : resourceKind === 'models' ? await flightlogApi.models.get(recordId)
        : resourceKind === 'airfields' ? await flightlogApi.airfields.get(recordId)
          : resourceKind === 'batteries' ? await flightlogApi.batteries.get(recordId)
            : await flightlogApi.flights.get(recordId)
    if (!isCurrentLoad()) return
    record.value = detail
    beginEdit()
    editing.value = false
    const [allPilots, allModels, allAirfields] = await Promise.all([
      fetchAllPages((page) => flightlogApi.pilots.list(page)),
      fetchAllPages((page) => flightlogApi.models.list(page)),
      fetchAllPages((page) => flightlogApi.airfields.list(page)),
    ])
    if (!isCurrentLoad()) return
    pilots.value = allPilots
    models.value = allModels
    airfields.value = allAirfields
    pilotNames.value = new Map(pilots.value.map((pilot) => [pilot.id ?? 0, pilot.name ?? 'Unnamed pilot']))
    modelNames.value = new Map(models.value.map((model) => [model.id ?? 0, model.name ?? 'Unnamed model']))
    airfieldNames.value = new Map(airfields.value.map((field) => [field.id ?? 0, field.name ?? 'Unnamed airfield']))
    if (kind.value === 'airfields' && (detail as AirfieldResponse).canEdit) {
      await loadShares(isCurrentLoad)
    } else {
      shares.value = []
    }
    if (kind.value === 'pilots' && auth.hasRole('ADMIN')) {
      const allUsers = await fetchAllPages((page) => flightlogApi.users.list(page))
      if (!isCurrentLoad()) return
      users.value = allUsers
      userNames.value = new Map(users.value.map((user) => [user.id ?? 0, user.username ?? 'Unnamed manager']))
    }

    if (resourceKind === 'batteries') busy.value = false
    await Promise.all([loadRelated(relatedPage.value, isCurrentLoad),
      kind.value === 'models' ? loadMaintenance(maintenancePage.value, isCurrentLoad) : Promise.resolve(),
      loadComments(commentPage.value, isCurrentLoad), loadAudit(auditPage.value, isCurrentLoad),
      kind.value === 'batteries' ? loadCharges(chargePage.value, isCurrentLoad) : Promise.resolve(),
      kind.value === 'batteries' ? loadBatteryHealthCharges(isCurrentLoad) : Promise.resolve()])
  } catch (cause) {
    if (isCurrentLoad()) {
      error.value = cause instanceof ApiError ? cause.message : 'Unable to load this record.'
      record.value = null
    }
  } finally {
    if (isCurrentLoad()) busy.value = false
  }
}

async function loadShares(isCurrent = isCurrentRecordGuard()): Promise<void> {
  const recordId = id.value
  sharesBusy.value = true
  sharesLoadError.value = ''
  try {
    const all: import('../../services/flightlogApi').AirfieldShareResponse[] = []
    const first = await flightlogApi.airfields.shares(recordId, 0, 100)
    all.push(...first.content)
    for (let page = 1; page < first.totalPages; page++) {
      if (!isCurrent()) return
      all.push(...(await flightlogApi.airfields.shares(recordId, page, 100)).content)
    }
    if (isCurrent()) shares.value = all
  } catch (cause) {
    if (isCurrent()) sharesLoadError.value = cause instanceof ApiError ? cause.message : 'Unable to load shares.'
  } finally {
    if (isCurrent()) sharesBusy.value = false
  }
}

async function grantShare(): Promise<void> {
  if (!sharePilotId.value || shareBusy.value) return
  const recordId = id.value
  const visit = visitGeneration
  const isCurrent = () => visit === visitGeneration && kind.value === 'airfields' && id.value === recordId
  const pilotId = sharePilotId.value
  shareBusy.value = true
  shareError.value = ''
  try {
    await flightlogApi.airfields.addShare(recordId, pilotId)
    if (!isCurrent()) return
    await load()
    if (!isCurrent()) return
    sharePilotId.value = 0
  } catch (cause) {
    if (isCurrent()) shareError.value = cause instanceof ApiError ? cause.message : 'Unable to grant share.'
  } finally {
    if (isCurrent()) shareBusy.value = false
  }

}

async function cancelShare(): Promise<void> {
  sharePilotId.value = 0
  await nextTick()
  sharePilotSelect.value?.focus()
}

async function revokeShare(pilotId: number): Promise<void> {
  if (shareBusy.value) return
  const recordId = id.value
  const visit = visitGeneration
  const isCurrent = () => visit === visitGeneration && kind.value === 'airfields' && id.value === recordId
  shareBusy.value = true
  shareError.value = ''
  try {
    await flightlogApi.airfields.removeShare(recordId, pilotId)
    if (!isCurrent()) return
    await load()
  } catch (cause) {
    if (isCurrent()) shareError.value = cause instanceof ApiError ? cause.message : 'Unable to revoke share.'
  } finally {
    if (isCurrent()) shareBusy.value = false
  }
}

function isCurrentRecordGuard(): () => boolean {
  const recordId = id.value
  const resourceKind = kind.value
  const operation = loadOperation
  return () => isCurrentRecord(recordId, resourceKind, operation)
}

function isCurrentRecord(recordId: number, resourceKind: ResourceKind, operation = loadOperation): boolean {
  return operation === loadOperation && id.value === recordId && kind.value === resourceKind
}

function beginEdit(): void {
  if (!record.value) return
  const item = record.value as Record<string, unknown>
  const takeoff = item.takeoffAt ? toLocalInput(new Date(String(item.takeoffAt))) : ''
  const guide = (item as ModelResponse).batteryCompatibility
  Object.assign(editDraft, { ...item, takeoffAt: takeoff, buildDate: item.buildDate ?? '',
    registration: item.registration ?? '', description: item.description ?? '', event: item.event ?? '',
    takeoffLandingCount: (item as FlightResponse).takeoffLandingCount ?? 1,
    purpose: (item as FlightResponse).purpose ?? '',
    weather: (item as FlightResponse).weather ?? '',
    temperatureCelsius: decimalDraftText((item as FlightResponse).temperatureCelsius),
    windSpeedKmh: decimalDraftText((item as FlightResponse).windSpeedKmh),
    windGustKmh: decimalDraftText((item as FlightResponse).windGustKmh),
    windDirectionDegrees: decimalDraftText((item as FlightResponse).windDirectionDegrees),
    airPressureHpa: decimalDraftText((item as FlightResponse).airPressureHpa),
    humidityPercent: decimalDraftText((item as FlightResponse).humidityPercent),
    sunDurationSeconds: decimalDraftText((item as FlightResponse).sunDurationSeconds),
    weatherCategory: (item as FlightResponse).weatherCategory ?? '',
    energyUsedWh: decimalDraftText((item as FlightResponse).energyUsedWh),
    fuelUsedMl: decimalDraftText((item as FlightResponse).fuelUsedMl),
    motorRunTimeSeconds: decimalDraftText((item as FlightResponse).motorRunTimeSeconds),
    weightGrams: (item as BatteryResponse).weightGrams ?? '',
    cRating: item.cRating ?? '', chargeCRating: item.chargeCRating ?? '',
    maxDischargeCRating: item.maxDischargeCRating ?? '', cycles: item.cycles ?? '',
    manufacturer: item.manufacturer ?? '', batteryType: item.batteryType ?? '', purchaseDate: item.purchaseDate ?? '',
    minCells: guide?.minCells ?? '', maxCells: guide?.maxCells ?? '',
    minCapacity: guide?.minCapacity ?? '', maxCapacity: guide?.maxCapacity ?? '',
    minWeightGrams: guide?.minWeightGrams ?? '', maxWeightGrams: guide?.maxWeightGrams ?? '',
    wingspanMm: (item as ModelResponse).wingspanMm ?? '', lengthMm: (item as ModelResponse).lengthMm ?? '',
    sourceUrl: (item as ModelResponse).sourceUrl ?? '', notes: (item as ModelResponse).notes ?? '',
    elevationMeters: (item as AirfieldResponse).elevationMeters ?? '',
    websiteUrl: (item as AirfieldResponse).websiteUrl ?? '', madbId: (item as AirfieldResponse).madbId ?? '' })
  editAirfieldTypes.value = [...((item as AirfieldResponse).types ?? [])]
  airfieldOwnerDraft.value = (item as AirfieldResponse).ownerPilotId ?? null
  airfieldVisibilityDraft.value = (item as AirfieldResponse).visibility ?? 'PUBLIC'
  formError.value = ''
  Object.keys(editFieldErrors).forEach((key) => delete editFieldErrors[key])
  invalidateEditWeatherSuggestion()
  editImageFile.value = null
}

async function requestEditWeatherSuggestion(): Promise<void> {
  const flight = record.value as FlightResponse | null
  const outcome = await requestEditWeatherSuggestionRequest(
    { airfieldId: flight?.airfieldId, takeoffAt: editDraft.takeoffAt },
    (suggestion) => applyWeatherSuggestion(editDraft as WeatherSuggestionDraft, suggestion),
  )
  if (outcome !== 'stale') {
    await nextTick()
    editWeatherSuggestionButton.value?.focus()
  }
}

function editFocusableElements(): HTMLElement[] {
  const root = editDialog.value
  if (!root) return []
  return [...root.querySelectorAll<HTMLElement>('a[href], button, input, select, textarea, [tabindex]:not([tabindex="-1"])')]
    .filter((element) => !(element as HTMLButtonElement).disabled
      && element.getAttribute('aria-hidden') !== 'true'
      && (element as HTMLInputElement).type !== 'hidden')
}

async function openEdit(): Promise<void> {
  if (!canEdit.value) return
  beginEdit()
  editing.value = true
  await nextTick()
  const firstFieldIds: Record<ResourceKind, string> = {
    pilots: '#edit-pilot-name', models: '#edit-model-name', batteries: '#edit-battery-name',
    flights: '#edit-flight-takeoff', airfields: '#edit-airfield-name',
  }
  const preferred = editDialog.value?.querySelector<HTMLElement>(firstFieldIds[kind.value])
  const target = preferred && !(preferred as HTMLInputElement).disabled
    ? preferred : editFocusableElements()[0]
  target?.focus()
}

async function dismissEdit(): Promise<void> {
  if (saving.value) return
  beginEdit()
  editing.value = false
  await nextTick()
  if (canEdit.value) editTrigger.value?.focus()
}

function trapEditFocus(event: KeyboardEvent): void {
  if (event.key !== 'Tab') return
  const items = editFocusableElements()
  if (!items.length) {
    event.preventDefault()
    return
  }
  const first = items[0]
  const last = items[items.length - 1]
  const active = document.activeElement
  if (event.shiftKey) {
    if (active === first || !editDialog.value?.contains(active)) {
      event.preventDefault()
      last.focus()
    }
  } else if (active === last || !editDialog.value?.contains(active)) {
    event.preventDefault()
    first.focus()
  }
}

function handleEditDocumentKeydown(event: KeyboardEvent): void {
  if (event.key !== 'Escape' || event.defaultPrevented) return
  if (kind.value === 'airfields' || !canEdit.value || !editing.value) return
  event.preventDefault()
  void dismissEdit()
}

watch(() => kind.value !== 'airfields' && canEdit.value && editing.value, (open) => {
  if (open) document.addEventListener('keydown', handleEditDocumentKeydown)
  else document.removeEventListener('keydown', handleEditDocumentKeydown)
})

function airfieldEditFocusableElements(): HTMLElement[] {
  const root = airfieldEditDialog.value
  if (!root) return []
  return [...root.querySelectorAll<HTMLElement>('a[href], button, input, select, textarea, [tabindex]:not([tabindex="-1"])')]
    .filter((element) => !(element as HTMLButtonElement).disabled
      && element.getAttribute('aria-hidden') !== 'true'
      && (element as HTMLInputElement).type !== 'hidden')
}

async function openAirfieldEdit(): Promise<void> {
  if (!canEdit.value) return
  beginEdit()
  editing.value = true
  await nextTick()
  const preferred = airfieldEditDialog.value?.querySelector<HTMLElement>('#edit-airfield-name')
  const target = preferred && !(preferred as HTMLInputElement).disabled
    ? preferred : airfieldEditFocusableElements()[0]
  target?.focus()
}

async function dismissAirfieldEdit(): Promise<void> {
  if (saving.value) return
  beginEdit()
  editing.value = false
  await nextTick()
  if (canEdit.value) editTrigger.value?.focus()
}

function trapAirfieldEditFocus(event: KeyboardEvent): void {
  if (event.key !== 'Tab') return
  const items = airfieldEditFocusableElements()
  if (!items.length) {
    event.preventDefault()
    return
  }
  const first = items[0]
  const last = items[items.length - 1]
  const active = document.activeElement
  if (event.shiftKey) {
    if (active === first || !airfieldEditDialog.value?.contains(active)) {
      event.preventDefault()
      last.focus()
    }
  } else if (active === last || !airfieldEditDialog.value?.contains(active)) {
    event.preventDefault()
    first.focus()
  }
}

function handleAirfieldEditDocumentKeydown(event: KeyboardEvent): void {
  if (event.key !== 'Escape' || event.defaultPrevented) return
  if (kind.value !== 'airfields' || !canEdit.value || !editing.value) return
  event.preventDefault()
  void dismissAirfieldEdit()
}

watch(() => kind.value === 'airfields' && canEdit.value && editing.value, (open) => {
  if (open) document.addEventListener('keydown', handleAirfieldEditDocumentKeydown)
  else document.removeEventListener('keydown', handleAirfieldEditDocumentKeydown)
})

async function savePilot(): Promise<boolean> {
  record.value = await flightlogApi.pilots.update(id.value, { name: String(editDraft.name),
    description: String(editDraft.description), registration: String(editDraft.registration) || undefined } as PilotRequest)
  if (!editImageFile.value) return true
  try {
    record.value = await flightlogApi.pilots.uploadImage(id.value, editImageFile.value)
    editImageFile.value = null
    imageVersion.value++
    return true
  } catch (cause) {
    formError.value = `The details were saved, but the image could not be uploaded: ${cause instanceof ApiError ? cause.message : 'Unexpected error.'}`
    return false
  }
}

async function saveModel(): Promise<boolean> {
  record.value = await flightlogApi.models.update(id.value, { name: String(editDraft.name),
    buildDate: String(editDraft.buildDate) || undefined, status: String(editDraft.status) as ModelStatus,
    type: String(editDraft.type) as ModelType,
    batteryCompatibility: {
      minCells: nullableDraftNumber(editDraft.minCells),
      maxCells: nullableDraftNumber(editDraft.maxCells),
      minCapacity: nullableDraftNumber(editDraft.minCapacity),
      maxCapacity: nullableDraftNumber(editDraft.maxCapacity),
      minWeightGrams: nullableDraftNumber(editDraft.minWeightGrams),
      maxWeightGrams: nullableDraftNumber(editDraft.maxWeightGrams),
    },
    wingspanMm: nullableDraftNumber(editDraft.wingspanMm),
    lengthMm: nullableDraftNumber(editDraft.lengthMm),
    weightGrams: nullableDraftNumber(editDraft.weightGrams),
    manufacturer: String(editDraft.manufacturer ?? '').trim() || null,
    sourceUrl: String(editDraft.sourceUrl ?? '').trim() || null,
    notes: String(editDraft.notes ?? '').trim() || null } as ModelUpdateRequest)
  imageVersion.value++
  if (!editImageFile.value) return true
  try {
    record.value = await flightlogApi.models.uploadImage(id.value, editImageFile.value)
    editImageFile.value = null
    return true
  } catch (cause) {
    formError.value = `The details were saved, but the image could not be uploaded: ${cause instanceof ApiError ? cause.message : 'Unexpected error.'}`
    return false
  }

}

async function resetImage(): Promise<void> {
  saving.value = true
  formError.value = ''
  try {
    record.value = kind.value === 'pilots'
      ? await flightlogApi.pilots.removeImage(id.value)
      : await flightlogApi.models.removeImage(id.value)
    imageVersion.value++
  } catch (cause) {
    formError.value = cause instanceof ApiError ? cause.message
      : kind.value === 'pilots' ? 'Unable to restore the placeholder image.' : 'Unable to restore the default image.'
  } finally {
    saving.value = false
  }
}

async function saveEdit(): Promise<void> {
  if (!record.value || saving.value) return
  const recordId = id.value
  const resourceKind = kind.value
  const operation = ++saveOperation
  const visit = visitGeneration
  const isCurrentOperation = () => visit === visitGeneration && operation === saveOperation
    && isCurrentRecord(recordId, resourceKind)
  saving.value = true
  formError.value = ''
  Object.keys(editFieldErrors).forEach((key) => delete editFieldErrors[key])
  if (kind.value === 'flights' && (!Number.isInteger(Number(editDraft.takeoffLandingCount))
      || Number(editDraft.takeoffLandingCount) < 1 || Number(editDraft.takeoffLandingCount) > 2147483647)) {
    editFieldErrors.takeoffLandingCount = 'Enter a whole number from 1 to 2147483647.'
    saving.value = false
    return
  }
  try {
    if (kind.value === 'pilots') {
      if (!(await savePilot())) return
    } else if (kind.value === 'models') {
      if (!(await saveModel())) return
    } else if (kind.value === 'airfields') {
      const airfield = record.value as AirfieldResponse
      const elevation = nullableDraftNumber(editDraft.elevationMeters)
      if (elevation !== null && (!Number.isFinite(elevation) || elevation < -100000 || elevation > 100000)) {
        editFieldErrors.elevationMeters = 'Enter an elevation from -100000 to 100000 metres.'
        saving.value = false
        return
      }
      const updated = await flightlogApi.airfields.update(recordId, { name: String(editDraft.name),
        latitude: Number(editDraft.latitude), longitude: Number(editDraft.longitude),
        elevationMeters: elevation, types: [...editAirfieldTypes.value],
        websiteUrl: String(editDraft.websiteUrl) || null, madbId: String(editDraft.madbId) || null,
        ...(auth.hasRole('ADMIN') && airfieldOwnerDraft.value !== (airfield.ownerPilotId ?? null)
          ? { ownerPilotId: airfieldOwnerDraft.value } : {}),
        ...(airfieldVisibilityDraft.value !== (airfield.visibility ?? 'PUBLIC')
          ? { visibility: airfieldVisibilityDraft.value } : {}) } as AirfieldRequest)
      if (!isCurrentOperation()) return
      record.value = updated
    } else if (kind.value === 'batteries') {
      const updated = await flightlogApi.batteries.update(recordId, { name: String(editDraft.name), cellCount: Number(editDraft.cellCount), capacity: Number(editDraft.capacity), cRating: nullableDraftNumber(editDraft.cRating), chargeCRating: nullableDraftNumber(editDraft.chargeCRating), maxDischargeCRating: nullableDraftNumber(editDraft.maxDischargeCRating), manufacturer: String(editDraft.manufacturer ?? '').trim() || null, batteryType: String(editDraft.batteryType ?? '').trim() || null, cycles: nullableDraftNumber(editDraft.cycles), purchaseDate: String(editDraft.purchaseDate ?? '') || null, weightGrams: nullableDraftNumber(editDraft.weightGrams) } as BatteryUpdateRequest)
      if (!isCurrentOperation()) return
      record.value = updated
    } else {
      const flight = record.value as FlightResponse
      const corrected = await flightlogApi.flights.correct(recordId, { pilotId: Number(flight.pilotId),
        airfieldId: flight.airfieldId ?? null, modelId: Number(flight.modelId), batteryIds: flight.batteryIds ?? [],
        takeoffAt: new Date(String(editDraft.takeoffAt)).toISOString(), durationSeconds: Number(editDraft.durationSeconds),
        takeoffLandingCount: Number(editDraft.takeoffLandingCount), event: String(editDraft.event) || undefined,
        batteryConnectionMode: flight.batteryConnectionMode ?? null,
        purpose: (String(editDraft.purpose ?? '') || null) as FlightRequest['purpose'],
        weather: String(editDraft.weather ?? '').trim() || null,
        temperatureCelsius: nullableDraftNumber(editDraft.temperatureCelsius),
        windSpeedKmh: nullableDraftNumber(editDraft.windSpeedKmh),
        windGustKmh: nullableDraftNumber(editDraft.windGustKmh),
        windDirectionDegrees: nullableDraftNumber(editDraft.windDirectionDegrees),
        airPressureHpa: nullableDraftNumber(editDraft.airPressureHpa),
        humidityPercent: nullableDraftNumber(editDraft.humidityPercent),
        sunDurationSeconds: nullableDraftNumber(editDraft.sunDurationSeconds),
        weatherCategory: (String(editDraft.weatherCategory ?? '') || null) as FlightRequest['weatherCategory'],
        energyUsedWh: nullableDraftNumber(editDraft.energyUsedWh),
        fuelUsedMl: nullableDraftNumber(editDraft.fuelUsedMl),
        motorRunTimeSeconds: nullableDraftNumber(editDraft.motorRunTimeSeconds) } as FlightRequest)
      if (!isCurrentOperation()) return
      record.value = corrected
      editing.value = false
      await load()
      if (!isCurrentOperation()) return
      await nextTick()
      if (canEdit.value) editTrigger.value?.focus()
      return
    }
    if (!isCurrentOperation()) return
    editing.value = false
    await load()
    if (isCurrentOperation()) {
      await nextTick()
      if (isCurrentOperation() && canEdit.value) editTrigger.value?.focus()
    }
  } catch (cause) {
    if (!isCurrentOperation()) return
    if (cause instanceof ApiError) Object.assign(editFieldErrors, cause.fieldErrors)
    formError.value = cause instanceof ApiError ? cause.message : 'Unable to save these changes.'
    if (resourceKind === 'flights' && cause instanceof ApiError && cause.status === 403) {
      const draft = { ...editDraft }
      await load()
      if (!isCurrentOperation()) return
      Object.assign(editDraft, draft)
      formError.value = cause.message
      editing.value = canEdit.value
    }
  } finally {
    if (isCurrentOperation()) saving.value = false
  }
}

async function changeStatus(event: Event): Promise<void> {
  const status = (event.target as HTMLSelectElement).value as ModelStatus
  try {
    record.value = await flightlogApi.models.setStatus(id.value, { status })
    await loadAudit()
  } catch (cause) {
    error.value = cause instanceof ApiError ? cause.message : 'Unable to change model status.'
  }
}

async function loadRelated(page = relatedPage.value, isCurrentVisit?: () => boolean): Promise<void> {
  const recordId = id.value
  const resourceKind = kind.value
  const operation = loadOperation
  const isCurrent = () => isCurrentRecord(recordId, resourceKind, operation) && (isCurrentVisit?.() ?? true)
  relatedBusy.value = true
  relatedPage.value = page
  try {
    if (resourceKind === 'models') {
      const result = await flightlogApi.flights.list({ modelId: recordId, page })
      if (!isCurrent()) return
      relatedFlights.value = result
    } else if (resourceKind === 'pilots') {
      const pilotId = recordId
      const [flightPage, pilotModels, batteryPage] = await Promise.all([
        flightlogApi.flights.list({ pilotId, page }),
        fetchAllPages((modelPage) => flightlogApi.models.list(modelPage, 20, pilotId)),
        fetchAllPages((batteryPage) => flightlogApi.batteries.list(batteryPage)),
      ])
      if (!isCurrent()) return
      relatedFlights.value = flightPage
      models.value = pilotModels
      batteries.value = batteryPage.filter((battery) =>
        battery.pilots?.some((pilot) => pilot.id === pilotId))
    } else if (resourceKind === 'airfields') {
      const result = await flightlogApi.flights.list({ airfieldId: recordId, page })
      if (!isCurrent()) return
      relatedFlights.value = result
    } else if (resourceKind === 'batteries') {
      const result = await flightlogApi.flights.list({ batteryId: recordId, page })
      if (!isCurrent()) return
      relatedFlights.value = result
    }
  } catch (cause) {
    if (isCurrent() && cause instanceof ApiError) error.value = cause.message
  } finally {
    if (isCurrent()) relatedBusy.value = false
  }
}

async function loadMaintenance(page = maintenancePage.value, isCurrentVisit?: () => boolean): Promise<void> {
  const recordId = id.value
  const resourceKind = kind.value
  const operation = loadOperation
  const isCurrent = () => isCurrentRecord(recordId, resourceKind, operation) && (isCurrentVisit?.() ?? true)
  maintenanceBusy.value = true
  maintenancePage.value = page
  try {
    const result = await flightlogApi.models.maintenance(recordId, page)
    if (!isCurrent()) return
    maintenancePageData.value = result
    maintenanceEntries.value = maintenancePageData.value.content
  } catch (cause) {
    if (isCurrent() && cause instanceof ApiError) maintenanceError.value = cause.message
  } finally {
    if (isCurrent()) maintenanceBusy.value = false
  }
}

async function loadCharges(page = chargePage.value, isCurrentVisit?: () => boolean): Promise<void> {
  const recordId = id.value
  const resourceKind = kind.value
  const operation = loadOperation
  const isCurrent = () => isCurrentRecord(recordId, resourceKind, operation) && (isCurrentVisit?.() ?? true)
  chargePage.value = page
  chargeBusy.value = true
  try {
    const result = await flightlogApi.batteries.charges(recordId, page)
    if (!isCurrent()) return
    charges.value = result.content
    chargePageData.value = result
  } catch (cause) {
    if (isCurrent() && cause instanceof ApiError) chargeError.value = cause.message
  } finally {
    if (isCurrent()) chargeBusy.value = false
  }
}

async function loadBatteryHealthCharges(isCurrentVisit?: () => boolean): Promise<void> {
  if (kind.value !== 'batteries' || !record.value) return
  const recordId = id.value
  const resourceKind = kind.value
  const operation = loadOperation
  const generation = ++batteryHealthLoadGeneration
  const isCurrent = () => generation === batteryHealthLoadGeneration
    && isCurrentRecord(recordId, resourceKind, operation)
    && (isCurrentVisit?.() ?? true)
  batteryHealthBusy.value = true
  batteryHealthError.value = ''
  batteryHealthCharges.value = []
  try {
    const all: ChargeResponse[] = []
    let page = 0
    let totalPages = 1
    do {
      const result = await flightlogApi.batteries.charges(recordId, page)
      if (!isCurrent()) return
      all.push(...result.content)
      totalPages = Number.isFinite(result.totalPages) ? Math.max(0, result.totalPages) : 0
      page += 1
    } while (page < totalPages)
    if (!isCurrent()) return
    batteryHealthCharges.value = all
  } catch (cause) {
    if (!isCurrent()) return
    batteryHealthError.value = cause instanceof ApiError
      ? cause.message
      : 'Unable to load battery health charts.'
  } finally {
    if (isCurrent()) batteryHealthBusy.value = false
  }
}

function retryBatteryHealth(): void {
  void loadBatteryHealthCharges()
}

async function loadComments(page = commentPage.value, isCurrentVisit?: () => boolean): Promise<void> {
  const recordId = id.value
  const resourceKind = kind.value
  const operation = loadOperation
  const isCurrent = () => isCurrentRecord(recordId, resourceKind, operation) && (isCurrentVisit?.() ?? true)
  commentsBusy.value = true
  commentPage.value = page
  try {
    const result = await flightlogApi.comments.list(resourceKind, recordId, page)
    if (!isCurrent()) return
    comments.value = result
  } catch (cause) {
    if (isCurrent() && cause instanceof ApiError) commentError.value = cause.message
  } finally {
    if (isCurrent()) commentsBusy.value = false
  }
}

async function loadAudit(page = auditPage.value, isCurrentVisit?: () => boolean): Promise<void> {
  const recordId = id.value
  const resourceKind = kind.value
  const operation = loadOperation
  const isCurrent = () => isCurrentRecord(recordId, resourceKind, operation) && (isCurrentVisit?.() ?? true)
  auditBusy.value = true
  auditPage.value = page
  try {
    const result = await flightlogApi.audit.list(resourceKind, recordId, page)
    if (!isCurrent()) return
    audit.value = result
  } catch (cause) {
    if (isCurrent() && cause instanceof ApiError) error.value = cause.message
  } finally {
    if (isCurrent()) auditBusy.value = false
  }
}

async function addComment(): Promise<void> {
  if (!commentText.value) return
  saving.value = true
  commentError.value = ''
  try {
    await flightlogApi.comments.add(kind.value, id.value, { text: commentText.value } as CommentRequest)
    commentText.value = ''
    await Promise.all([loadComments(0), loadAudit(0)])
  } catch (cause) {
    commentError.value = cause instanceof ApiError ? cause.message : 'Unable to add comment.'
  } finally {
    saving.value = false
  }
}

async function addMaintenance(): Promise<void> {
  saving.value = true
  maintenanceError.value = ''
  try {
    await flightlogApi.models.addMaintenance(id.value, { date: maintenanceDraft.date, testEntry: maintenanceDraft.testEntry } as MaintenanceRequest)
    maintenanceOpen.value = false
    await Promise.all([loadMaintenance(0), loadAudit(0)])
  } catch (cause) {
    maintenanceError.value = cause instanceof ApiError ? cause.message : 'Unable to record maintenance.'
  } finally {
    saving.value = false
  }
}

async function submitCharge(): Promise<void> {
  if (!record.value || !('cellCount' in record.value) || saving.value) return
  const recordId = id.value
  const visit = visitGeneration
  const isCurrent = () => visit === visitGeneration && isCurrentRecord(recordId, 'batteries')
  const cellCount = record.value.cellCount ?? 0
  chargeError.value = ''
  Object.keys(chargeErrors).forEach((key) => delete chargeErrors[key])
  const voltageError = validateCellVoltages(chargeDraft.cellVoltages, cellCount)
  if (voltageError) chargeErrors.cellVoltages = voltageError
  const resistanceError = validateCellResistances(chargeDraft.cellResistances, cellCount)
  if (resistanceError) chargeErrors.cellResistances = resistanceError
  if (Object.keys(chargeErrors).length) return
  saving.value = true
  try {
    await flightlogApi.batteries.charge(recordId, { chargedAt: new Date(chargeDraft.chargedAt).toISOString(),
      capacityCharged: chargeDraft.capacityCharged, cellVoltages: chargeDraft.cellVoltages.map(Number),
      cellResistances: cellResistanceValues(chargeDraft.cellResistances) })
    if (!isCurrent()) return
    chargeOpen.value = false
    chargeDraft.capacityCharged = 0
    chargeDraft.cellVoltages = createCellVoltageDraft(cellCount)
    chargeDraft.cellResistances = createCellResistanceDraft(cellCount)
    relatedPage.value = 0
    await load()
    if (!isCurrent()) return
    await nextTick()
    if (isCurrent()) chargeTrigger.value?.focus()
  } catch (cause) {
    if (isCurrent()) chargeError.value = cause instanceof ApiError ? cause.message : 'Unable to record this charge.'
  } finally {
    if (isCurrent()) saving.value = false
  }
}

function cancelCharge(): void {
  chargeOpen.value = false
  nextTick(() => chargeTrigger.value?.focus())
}

async function confirmRetire(): Promise<void> {
  if (!window.confirm('Retire this battery? It will remain in history but cannot be flown or charged.')) return
  try {
    await flightlogApi.batteries.retire(id.value)
    await Promise.all([load(), loadAudit(0)])
  } catch (cause) {
    error.value = cause instanceof ApiError ? cause.message : 'Unable to retire this battery.'
  }
}

function correctMaintenance(entry: MaintenanceResponse): void {
  correction.value = { id: Number(entry.id), date: String(entry.date), testEntry: Boolean(entry.testEntry) }
}

async function saveCorrection(): Promise<void> {
  if (!correction.value) return
  saving.value = true
  formError.value = ''
  try {
    await flightlogApi.models.correctMaintenance(correction.value.id, { date: correction.value.date, testEntry: correction.value.testEntry })
    correction.value = null
    await Promise.all([loadMaintenance(0), loadAudit(0)])
  } catch (cause) {
    formError.value = cause instanceof ApiError ? cause.message : 'Unable to correct maintenance.'
  } finally {
    saving.value = false
  }
}

async function addManager(): Promise<void> {
  if (!newManagerId.value) return
  saving.value = true
  try {
    record.value = await flightlogApi.pilots.addManager(id.value, { userId: newManagerId.value })
    newManagerId.value = 0
    await load()
  } catch (cause) {
    formError.value = cause instanceof ApiError ? cause.message : 'Unable to assign manager.'
  } finally {
    saving.value = false
  }
}

async function removeManager(userId: number): Promise<void> {
  try {
    await flightlogApi.pilots.removeManager(id.value, userId)
    await load()
  } catch (cause) {
    formError.value = cause instanceof ApiError ? cause.message : 'Unable to remove manager.'
  }
}

function relatedFlightLabel(flight: FlightResponse): string {
  if (kind.value === 'models') return pilotNames.value.get(Number(flight.pilotId)) ?? 'Unnamed pilot'
  if (kind.value === 'airfields') return modelNames.value.get(Number(flight.modelId)) ?? `Model #${flight.modelId}`
  return modelNames.value.get(Number(flight.modelId)) ?? 'Unnamed model'
}

async function openDeleteDialog(): Promise<void> {
  if (kind.value !== 'flights' || !canEdit.value || editing.value) return
  deleteError.value = ''
  deleteDialogOpen.value = true
  await nextTick()
  const target = deleteCancelButton.value ?? deleteFocusableElements()[0]
  target?.focus()
}

async function dismissDeleteDialog(): Promise<void> {
  if (deleteBusy.value) return
  deleteDialogOpen.value = false
  deleteError.value = ''
  await nextTick()
  if (canEdit.value) deleteTrigger.value?.focus()
}

function deleteFocusableElements(): HTMLElement[] {
  const root = deleteDialog.value
  if (!root) return []
  return [...root.querySelectorAll<HTMLElement>('a[href], button, input, select, textarea, [tabindex]:not([tabindex="-1"])')]
    .filter((element) => !(element as HTMLButtonElement).disabled
      && element.getAttribute('aria-hidden') !== 'true'
      && (element as HTMLInputElement).type !== 'hidden')
}

function trapDeleteFocus(event: KeyboardEvent): void {
  if (event.key !== 'Tab') return
  const items = deleteFocusableElements()
  if (!items.length) {
    event.preventDefault()
    return
  }
  const first = items[0]
  const last = items[items.length - 1]
  const active = document.activeElement
  if (event.shiftKey) {
    if (active === first || !deleteDialog.value?.contains(active)) {
      event.preventDefault()
      last.focus()
    }
  } else if (active === last || !deleteDialog.value?.contains(active)) {
    event.preventDefault()
    first.focus()
  }
}

function handleDeleteDocumentKeydown(event: KeyboardEvent): void {
  if (event.key !== 'Escape' || event.defaultPrevented || !deleteDialogOpen.value) return
  event.preventDefault()
  void dismissDeleteDialog()
}

watch(deleteDialogOpen, (open) => {
  if (open) document.addEventListener('keydown', handleDeleteDocumentKeydown)
  else document.removeEventListener('keydown', handleDeleteDocumentKeydown)
})

async function focusRegisterHeading(): Promise<void> {
  for (let attempt = 0; attempt < 5; attempt += 1) {
    const heading = document.querySelector<HTMLElement>('.page-heading h1')
    if (heading) {
      heading.setAttribute('tabindex', '-1')
      heading.focus()
      return
    }
    await nextTick()
  }
}

async function confirmDeleteFlight(): Promise<void> {
  if (deleteBusy.value || kind.value !== 'flights' || !record.value) return
  const recordId = id.value
  const visit = visitGeneration
  const isCurrent = () => visit === visitGeneration && kind.value === 'flights' && id.value === recordId
  deleteBusy.value = true
  deleteError.value = ''
  try {
    await flightlogApi.flights.delete(recordId)
    if (!isCurrent()) return
    deleteDialogOpen.value = false
    await router.push({ name: 'flights', query: route.query })
    await nextTick()
    await focusRegisterHeading()
  } catch (cause) {
    if (isCurrent()) {
      deleteError.value = cause instanceof ApiError ? cause.message : 'Unable to delete this flight.'
    }
  } finally {
    if (isCurrent()) deleteBusy.value = false
  }
}

function goBack(): void {
  const routeNames: Record<ResourceKind, string> = { pilots: 'pilots', models: 'models', airfields: 'airfields', flights: 'flights', batteries: 'batteries' }
  router.push({ name: routeNames[kind.value], query: route.query })
}

function copyFlight(): void {
  if (kind.value !== 'flights' || !canEdit.value || editing.value) return
  copyTooltipOpen.value = false
  void router.push({ name: 'flights', query: { copyFrom: String(id.value) } })
}

watch(() => [kind.value, id.value], () => {
  visitGeneration++
  shareBusy.value = false
  sharesBusy.value = false
  shareError.value = ''
  sharesLoadError.value = ''
  sharePilotId.value = 0
  editTooltipOpen.value = false
  copyTooltipOpen.value = false
  websiteTooltipOpen.value = false
  deleteDialogOpen.value = false
  deleteBusy.value = false
  deleteError.value = ''
  invalidateEditWeatherSuggestion()
  closeAeroclub()
  aeroclubPointerInside.value = false
  aeroclubFocusInside.value = false
  saveOperation++
  saving.value = false
  record.value = null
  chargePageData.value = null
  charges.value = []
  chargeBusy.value = false
  batteryHealthLoadGeneration++
  batteryHealthCharges.value = []
  batteryHealthBusy.value = false
  batteryHealthError.value = ''
  relatedFlights.value = null
  comments.value = null
  audit.value = null
  editing.value = false
  chargeOpen.value = false
  chargeError.value = ''
  formError.value = ''
  associationOperation++
  associationOpen.value = false
  associationLoading.value = false
  associationBusy.value = false
  associationError.value = ''
  stagedPilotIds.value = []
  void load()
})
watch(() => [editing.value, kind.value, id.value, editDraft.takeoffAt, editDraft.airfieldId], () => {
  invalidateEditWeatherSuggestion()
})
onMounted(() => {
  document.addEventListener('keydown', handleAeroclubDocumentKeydown)
  void load()
})
onBeforeUnmount(() => {
  document.removeEventListener('keydown', handleAeroclubDocumentKeydown)
  document.removeEventListener('keydown', handleAirfieldEditDocumentKeydown)
  document.removeEventListener('keydown', handleEditDocumentKeydown)
  document.removeEventListener('keydown', handleDeleteDocumentKeydown)
  invalidateEditWeatherSuggestion()
  visitGeneration++
  batteryHealthLoadGeneration++
  batteryHealthBusy.value = false
  if (kind.value !== 'airfields') return
  loadOperation++
  saveOperation++
})
</script>

<style scoped>
.detail-back-row { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin: -8px 0 18px; }
.detail-back-row .mono { color: var(--c-9aa59d); font-size: 9px; }
.detail-heading { align-items: center; }
.detail-title { display: flex; min-width: 0; align-items: center; gap: 16px; }
.airfield-heading .detail-title { flex: 1; }
.editable-heading .detail-title { flex: 1; }
.detail-title-copy { min-width: 0; }
.airfield-heading .detail-title-copy { position: relative; flex: 1; padding-right: 44px; }
.editable-heading .detail-title-copy { position: relative; flex: 1; padding-right: 44px; }
.detail-heading h1 { overflow-wrap: anywhere; }
.detail-header-icon { width: 32px; height: 32px; flex: 0 0 32px; color: var(--c-53665a); background: var(--surface); border: 1px solid var(--c-dfe4dc); }
.detail-header-icon:hover { color: var(--c-25322b); background: var(--c-f0f2ed); border-color: var(--c-bdc8be); }
.detail-header-link { color: var(--c-516d58); }
.airfield-header-meta, .battery-header-meta, .model-header-meta { position: relative; display: flex; flex-wrap: wrap; min-width: 0; align-items: center; gap: 8px; margin-top: 10px; }
.detail-badge { display: inline-flex; max-width: 100%; min-height: 23px; align-items: center; padding: 2px 8px; color: var(--c-516d58); background: var(--c-e8eee6); border: 1px solid var(--c-d4e0d2); border-radius: 3px; font-family: 'DM Mono', monospace; font-size: 10px; overflow-wrap: anywhere; }
.model-header-meta .detail-badge { gap: 4px; }
.model-header-meta .detail-badge .model-type-icon { flex: 0 0 auto; }
.detail-grid .detail-cell .health-cell { display: grid; grid-template-columns: 74px 24px 16px; align-items: center; column-gap: 6px; min-height: 23px; overflow-wrap: normal; color: var(--c-314036); font-size: 12px; }
.detail-grid .detail-cell .health-cell .status-chip { justify-content: center; color: var(--c-516d58); font-family: 'DM Mono', monospace; font-size: 10px; text-transform: none; }
.detail-grid .detail-cell .health-cell .status-chip.status-warning { color: var(--c-a56532); }
.detail-grid .detail-cell .health-cell .status-chip.status-danger { color: var(--c-b34f3c); }
.detail-grid .detail-cell .health-cell .health-score { display: block; color: var(--c-2b382f); font-family: 'DM Mono', monospace; font-size: 11px; font-variant-numeric: tabular-nums; text-align: right; text-transform: none; }
.detail-grid .detail-cell .health-cell .health-trend { display: inline-grid; width: 16px; height: 16px; place-items: center; color: var(--c-536158); }
.detail-grid .detail-cell .health-cell .health-unknown { grid-column: 1 / -1; color: var(--c-637168); font-family: inherit; font-size: 12px; text-transform: none; }
.battery-detail-health-panel .inline-state { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 10px; margin: 0; color: var(--c-637168); font-size: 11px; }
.battery-detail-health-panel .inline-state p { margin: 0; }
.battery-detail-health-panel .state-error { color: var(--c-a34938); }
.battery-detail-health-grid { display: grid; min-width: 0; grid-template-columns: repeat(auto-fit, minmax(min(280px, 100%), 1fr)); gap: 13px; }
@media (max-width: 680px) { .battery-detail-health-grid { grid-template-columns: minmax(0, 1fr); } }
.detail-icon-wrap { position: relative; display: inline-flex; flex: 0 0 auto; }
.detail-icon-wrap.aeroclub-control { position: static; }
.detail-icon-wrap.detail-edit-slot { position: absolute; top: 17px; right: 0; }
.detail-delete-control { display: inline-flex; margin-left: 8px; }
.icon-tooltip { position: absolute; z-index: 25; top: calc(100% + 6px); right: 0; width: max-content; max-width: min(320px, 70vw); padding: 6px 8px; color: var(--c-f4f4ee); background: var(--c-24352d); border-radius: 4px; font-size: 10px; line-height: 1.4; overflow-wrap: anywhere; box-shadow: 0 6px 20px var(--c-rgba-rgb16262020); }
.aeroclub-popover { position: absolute; z-index: 26; top: calc(100% + 6px); left: 0; right: auto; display: grid; width: min(360px, 86vw); gap: 6px; padding: 12px; background: var(--surface); border: 1px solid var(--c-dfe4dc); border-radius: 5px; box-shadow: 0 16px 44px var(--c-rgba-rgb16262020); }
.aeroclub-popover .detail-cell { min-height: 0; padding: 8px; }
.aeroclub-popover a { color: var(--c-2f4637); overflow-wrap: anywhere; text-decoration: underline; text-underline-offset: 2px; }
.airfield-metadata { display: grid; gap: 8px; margin-top: 12px; }
.airfield-metadata .detail-cell { min-height: 0; }
.airfield-edit-modal { display: flex; flex-direction: column; overflow: hidden; }
.airfield-edit-modal .modal-body { flex: 1 1 auto; min-height: 0; overflow-y: auto; }
.resource-edit-modal { display: flex; flex-direction: column; overflow: hidden; }
.resource-edit-modal .modal-body { flex: 1 1 auto; min-height: 0; overflow-y: auto; }
.section-band { margin: 0 0 13px; }
.airfield-detail-map { margin-top: 20px; }
.map-coverage-message { margin: 0 0 8px; padding: 9px 11px; color: var(--c-70452d); background: var(--c-fbf3ef); border-left: 3px solid var(--c-d45d3d); font-size: 11px; }
.section-band span { color: var(--c-85948a); font-size: 9px; }
.section-band h2 { margin-top: 5px; }
.manage-panel { display: grid; gap: 17px; margin-top: 15px; }
.manage-panel .section-band { margin: 0; }
.manage-panel .section-band h2 { font-size: 20px; }
.inline-action-row { display: flex; align-items: center; gap: 12px; }
.share-grant-field { display: grid; gap: 6px; margin-bottom: 12px; }
.share-action-row { flex-wrap: wrap; }
.share-action-row .form-control { flex: 1 1 260px; width: auto; min-width: 0; max-width: 100%; }
.manager-assignment { display: grid; gap: 12px; padding-top: 16px; border-top: 1px solid var(--c-e9ede7); }
.manager-assignment > div:first-child { display: grid; gap: 4px; }
.manager-assignment strong, .retire-row strong { color: var(--c-46564b); font-size: 11px; }
.manager-assignment span, .retire-row span { color: var(--c-8d9990); font-size: 10px; }
.manager-controls { display: flex; flex-wrap: wrap; gap: 8px; }
.manager-controls select { min-width: 210px; }
.manager-list { display: flex; flex-wrap: wrap; gap: 7px; }
.manager-tag { display: flex; align-items: center; gap: 4px; padding-left: 9px; color: var(--c-596b5e); background: var(--c-eef2ec); border: 1px solid var(--c-dfe7dc); border-radius: 4px; font-size: 10px; }
.manager-tag .icon-button { width: 27px; height: 27px; color: var(--c-809086); }
.retire-row { display: flex; align-items: center; justify-content: space-between; gap: 14px; padding-top: 15px; border-top: 1px solid var(--c-e9ede7); }
.retire-row > div { display: grid; gap: 4px; }
.button-danger { color: var(--c-a84d3a); background: var(--surface); border-color: var(--c-eacfc7); }
.button-danger:hover { background: var(--c-fff1eb); }
.detail-section { margin-top: 25px; }
.related-row { display: flex; min-height: 48px; align-items: center; gap: 13px; padding: 7px 0; color: var(--c-607066); border-bottom: 1px solid var(--c-edf0ec); }
.related-row:last-child { border-bottom: 0; }
.related-row > svg { margin-left: auto; color: var(--c-98a49b); }
.related-date { width: 84px; flex: 0 0 84px; color: var(--c-839087); font-family: 'DM Mono', monospace; font-size: 9px; }
.related-main { display: grid; gap: 3px; color: var(--c-3d4d42); font-size: 11px; font-weight: 700; }
.related-main small { color: var(--c-94a097); font-size: 9px; font-weight: 500; }
.maintenance-form { display: flex; flex-wrap: wrap; align-items: flex-end; gap: 13px; margin-bottom: 12px; }
.maintenance-form .form-field { min-width: 180px; flex: 1; }
.toggle-field { display: inline-flex; min-height: 39px; align-items: center; gap: 8px; color: var(--c-617067); font-size: 11px; }
.toggle-field input { width: 16px; height: 16px; accent-color: var(--c-527360); }
.maintenance-row { display: flex; min-height: 50px; align-items: center; gap: 12px; color: var(--c-73847a); border-bottom: 1px solid var(--c-edf0ec); }
.maintenance-row:last-child { border-bottom: 0; }
.maintenance-row > div { display: grid; gap: 3px; flex: 1; }
.maintenance-row strong { color: var(--c-3f5045); font-size: 11px; }
.maintenance-row span { color: var(--c-96a198); font-size: 9px; }
.charge-panel { display: grid; gap: 13px; margin-bottom: 12px; }
.charge-summary { margin: 0; color: var(--c-7d8c81); font-size: 10px; }
.charge-row { display: flex; align-items: center; justify-content: space-between; gap: 14px; padding: 12px 0; border-bottom: 1px solid var(--c-edf0ec); }
.charge-row:last-child { border-bottom: 0; }
.charge-date { display: grid; gap: 4px; }
.charge-date strong { color: var(--c-425248); font-size: 11px; }
.charge-date span { color: var(--c-8b978e); font-size: 9px; }
.voltage-list { display: flex; flex-wrap: wrap; gap: 7px; }
.voltage-list span { padding: 6px 7px; color: var(--c-718176); background: var(--c-f2f5f0); border: 1px solid var(--c-e3eae0); border-radius: 3px; font-family: 'DM Mono', monospace; font-size: 8px; }
.voltage-list strong { color: var(--c-435b49); font-size: 9px; }
.detail-lower-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 17px; margin-top: 26px; }
.detail-lower-grid .detail-section { min-width: 0; margin-top: 0; }
.activity-copy time { color: var(--c-a0aaa2); font-family: 'DM Mono', monospace; font-size: 9px; }
.audit-marker { background: var(--c-7c9e7d); }
.comment-form { display: grid; gap: 8px; margin-top: 14px; }
.comment-form textarea { min-height: 66px; }
.comment-submit { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
@media (max-width: 800px) { .detail-lower-grid { grid-template-columns: 1fr; } }
@media (max-width: 560px) { .detail-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } .related-row { align-items: flex-start; } .related-date { width: 68px; flex-basis: 68px; font-size: 8px; } .charge-row { align-items: flex-start; flex-direction: column; } .retire-row { align-items: flex-start; flex-direction: column; } .inline-action-row { align-items: flex-start; flex-direction: column; } .share-action-row .form-control { flex: 0 1 auto; width: 100%; } }
</style>