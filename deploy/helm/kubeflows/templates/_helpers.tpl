{{- define "routeService.container" -}}
image: {{ .Values.registry }}/route-service:{{ required "routeService.tag is required" .Values.routeService.tag }}
securityContext:
  allowPrivilegeEscalation: false
  runAsNonRoot: true
  capabilities: { drop: [ALL] }
resources: {{- toYaml .Values.routeService.resources | nindent 2 }}
envFrom:
  - configMapRef: { name: route-service }
{{- end }}

{{- define "routeService.databaseLogin" -}}
- name: SPRING_DATASOURCE_USERNAME
  valueFrom:
    secretKeyRef: { name: postgres-credentials, key: POSTGRES_USER }
- name: SPRING_DATASOURCE_PASSWORD
  valueFrom:
    secretKeyRef: { name: postgres-credentials, key: POSTGRES_PASSWORD }
{{- end }}
