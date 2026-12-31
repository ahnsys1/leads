# Poznámky k nasazení — `leads`

Aplikace `{{ .Chart.Name }}` (release: `{{ .Release.Name }}`) byla nasazena.

## Přístup k aplikaci

{{- if .Values.ingress.enabled }}

- **URL aplikace:** `http{{ if .Values.ingress.tls }}s{{ end }}://{{ .Values.ingress.host }}/`
- **API health check:** `http{{ if .Values.ingress.tls }}s{{ end }}://{{ .Values.ingress.host }}/api/health`

{{- else }}

Port-forward pro lokální přístup:

```bash
kubectl port-forward svc/{{ include "leads.fullname" . }}-frontend 4200:{{ .Values.frontend.service.port }}
kubectl port-forward svc/{{ include "leads.fullname" . }}-backend 8080:{{ .Values.backend.service.port }}
```

{{- end }}

## Canary deployment

{{- if .Values.canary.enabled }}

**Canary deployment je aktivní:**

- **Způsob směrování:** `{{ .Values.canary.trafficRouting }}`
  {{- if eq .Values.canary.trafficRouting "ingress" }}
- **Váha (procento provozu):** `{{ .Values.canary.weight }}%`
  {{- if .Values.canary.header }}
- **Header:** `{{ .Values.canary.header }}={{ .Values.canary.headerValue | default "always" }}`
  {{- end }}
  {{- if .Values.canary.cookie }}
- **Cookie:** `{{ .Values.canary.cookie }}=always`
  {{- end }}
  {{- end }}

### Povýšení canary na stable

```bash
helm upgrade {{ .Release.Name }} ./helm/leads \
  --set backend.image.tag={{ .Values.canary.backend.image.tag }} \
  --set frontend.image.tag={{ .Values.canary.frontend.image.tag }} \
  --set canary.enabled=false
```

### Rychlý rollback canary

```bash
helm upgrade {{ .Release.Name }} ./helm/leads --set canary.enabled=false
```

{{- else }}

### Aktivace Canary deploymentu

```bash
helm upgrade {{ .Release.Name }} ./helm/leads -f ./helm/leads/values-canary.yaml
```

{{- end }}
