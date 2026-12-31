# Helm chart pro aplikaci `leads`

Tento Helm chart nasazuje celou aplikaci **Leads Platform** (PostgreSQL 17, Spring Boot backend, Angular/Nginx frontend) do Kubernetes s vestavěnou podporou pro **Canary deployment**.

## Instalace (pouze stable)

```bash
helm upgrade --install leads ./helm/leads \
  --set backend.image.tag=1.0.0 \
  --set frontend.image.tag=1.0.0 \
  --set postgres.auth.password='silne-heslo' \
  --set backend.env.jwtSecret='min-32-znaku-dlouhy-nahodny-jwt-secret'
```

## Canary deployment

Chart podporuje dva režimy směrování provozu (`canary.trafficRouting`):

1. **`ingress` (výchozí)** — vytvoří oddělené Service (`*-backend-canary`, `*-frontend-canary`) a canary Ingress s anotacemi pro **NGINX Ingress Controller**:
   - `nginx.ingress.kubernetes.io/canary-weight` (např. `10` / `20` %)
   - volitelně `nginx.ingress.kubernetes.io/canary-by-header` (`X-Canary: always`)
   - volitelně `nginx.ingress.kubernetes.io/canary-by-cookie`
   - Canary frontend navíc automaticky používá `nginx-canary.conf`, který proxyuje `/api/` na canary backend.

2. **`service`** — stable Service vynechá selektor `app.kubernetes.io/track`, takže Kubernetes rozdělí provoz mezi stable a canary pody podle poměru replik (`backend.replicaCount` vs. `canary.backend.replicaCount`).

### Zapnutí Canary (20 % provozu + header `X-Canary: always`)

```bash
helm upgrade --install leads ./helm/leads -f ./helm/leads/values-canary.yaml
```

### Postupné navyšování provozu

```bash
helm upgrade leads ./helm/leads -f ./helm/leads/values-canary.yaml --set canary.weight=50
```

### Povýšení Canary na Stable

```bash
helm upgrade leads ./helm/leads \
  --set backend.image.tag=1.1.0-canary \
  --set frontend.image.tag=1.1.0-canary \
  --set canary.enabled=false
```

### Rollback Canary

```bash
helm upgrade leads ./helm/leads --set canary.enabled=false
# nebo kompletní rollback release:
helm rollback leads
```

## Ověření šablon

```bash
helm lint ./helm/leads
helm template leads ./helm/leads
helm template leads ./helm/leads -f ./helm/leads/values-canary.yaml
```
