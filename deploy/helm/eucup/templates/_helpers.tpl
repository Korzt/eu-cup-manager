{{/* Chart name, truncated to the 63-character DNS label limit. */}}
{{- define "eucup.name" -}}
{{- default .Chart.Name .Values.nameOverride | trunc 63 | trimSuffix "-" }}
{{- end }}

{{/* Release-scoped base name. */}}
{{- define "eucup.fullname" -}}
{{- if .Values.fullnameOverride }}
{{- .Values.fullnameOverride | trunc 63 | trimSuffix "-" }}
{{- else }}
{{- $name := default .Chart.Name .Values.nameOverride }}
{{- if contains $name .Release.Name }}
{{- .Release.Name | trunc 63 | trimSuffix "-" }}
{{- else }}
{{- printf "%s-%s" .Release.Name $name | trunc 63 | trimSuffix "-" }}
{{- end }}
{{- end }}
{{- end }}

{{- define "eucup.chart" -}}
{{- printf "%s-%s" .Chart.Name .Chart.Version | replace "+" "_" | trunc 63 | trimSuffix "-" }}
{{- end }}

{{/* Recommended labels. Call with (dict "ctx" $ "component" "backend"). */}}
{{- define "eucup.labels" -}}
helm.sh/chart: {{ include "eucup.chart" .ctx }}
{{ include "eucup.selectorLabels" . }}
app.kubernetes.io/version: {{ .ctx.Chart.AppVersion | quote }}
app.kubernetes.io/part-of: eucup
app.kubernetes.io/managed-by: {{ .ctx.Release.Service }}
{{- end }}

{{/* Selector labels: stable across upgrades. */}}
{{- define "eucup.selectorLabels" -}}
app.kubernetes.io/name: {{ include "eucup.name" .ctx }}
app.kubernetes.io/instance: {{ .ctx.Release.Name }}
app.kubernetes.io/component: {{ .component }}
{{- end }}

{{/* image: repository:tag, tag defaulting to the chart's appVersion. Call with (dict "ctx" $ "image" .Values.backend.image). */}}
{{- define "eucup.image" -}}
{{- printf "%s:%s" .image.repository (default .ctx.Chart.AppVersion .image.tag) }}
{{- end }}

{{- define "eucup.backend.fullname" -}}
{{- printf "%s-backend" (include "eucup.fullname" .) | trunc 63 | trimSuffix "-" }}
{{- end }}

{{- define "eucup.frontend.fullname" -}}
{{- printf "%s-frontend" (include "eucup.fullname" .) | trunc 63 | trimSuffix "-" }}
{{- end }}

{{- define "eucup.postgresql.fullname" -}}
{{- printf "%s-postgresql" (include "eucup.fullname" .) | trunc 63 | trimSuffix "-" }}
{{- end }}

{{/* Database connection, from the bundled PostgreSQL or externalDatabase. */}}
{{- define "eucup.db.host" -}}
{{- if .Values.postgresql.enabled }}{{ include "eucup.postgresql.fullname" . }}{{ else }}{{ required "externalDatabase.host is required when postgresql.enabled=false" .Values.externalDatabase.host }}{{ end }}
{{- end }}

{{- define "eucup.db.port" -}}
{{- if .Values.postgresql.enabled }}5432{{ else }}{{ .Values.externalDatabase.port }}{{ end }}
{{- end }}

{{- define "eucup.db.name" -}}
{{- if .Values.postgresql.enabled }}{{ .Values.postgresql.auth.database }}{{ else }}{{ .Values.externalDatabase.database }}{{ end }}
{{- end }}

{{- define "eucup.db.username" -}}
{{- if .Values.postgresql.enabled }}{{ .Values.postgresql.auth.username }}{{ else }}{{ .Values.externalDatabase.username }}{{ end }}
{{- end }}

{{/* Secret holding the database password, and its key. */}}
{{- define "eucup.db.secretName" -}}
{{- $existing := ternary .Values.postgresql.auth.existingSecret .Values.externalDatabase.existingSecret .Values.postgresql.enabled }}
{{- default (printf "%s-db" (include "eucup.fullname" .)) $existing }}
{{- end }}

{{- define "eucup.db.secretKey" -}}
{{- if and (not .Values.postgresql.enabled) .Values.externalDatabase.existingSecret }}{{ .Values.externalDatabase.existingSecretPasswordKey }}{{ else }}password{{ end }}
{{- end }}

{{/* Whether the chart creates the password Secret (no existingSecret given). */}}
{{- define "eucup.db.createSecret" -}}
{{- $existing := ternary .Values.postgresql.auth.existingSecret .Values.externalDatabase.existingSecret .Values.postgresql.enabled }}
{{- if not $existing }}true{{ end }}
{{- end }}

{{/* Container securityContext shared by every workload. */}}
{{- define "eucup.containerSecurityContext" -}}
allowPrivilegeEscalation: false
readOnlyRootFilesystem: true
capabilities:
  drop: ["ALL"]
{{- end }}
