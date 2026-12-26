#!/usr/bin/env python3
"""Read-only Docker topology evidence for SEC-012. Never output container environment."""
import argparse
import datetime
import json
import subprocess
import sys


def inspect(kind, name):
    result = subprocess.run(['docker', kind, 'inspect', name], capture_output=True, text=True, timeout=20)
    if result.returncode:
        raise RuntimeError(f'Docker could not inspect {kind}; check the name and read permissions')
    return json.loads(result.stdout)[0]


def evidence(container, gateway, network, expected_network):
    host = container['HostConfig']
    settings = container['NetworkSettings']
    labels = container['Config'].get('Labels') or {}
    bindings = host.get('PortBindings') or {}
    ports = settings.get('Ports') or {}
    networks = sorted(settings.get('Networks') or {})
    checks = {
        'running': bool(container['State']['Running']),
        'no_host_bindings': not any(bindings.values()),
        'no_runtime_port_bindings': not any(ports.values()),
        'no_publish_all_ports': not host.get('PublishAllPorts', False),
        'no_host_or_container_network_mode': host.get('NetworkMode') not in ('host', 'none')
            and not str(host.get('NetworkMode', '')).startswith('container:'),
        'only_expected_backend_network': networks == [expected_network],
        'local_bridge': network.get('Name') == expected_network and network.get('Driver') == 'bridge'
            and network.get('Scope') == 'local' and not network.get('Ingress', False),
        'proxy_disabled': str(labels.get('traefik.enable', 'false')).lower() == 'false'
            and not any(key.startswith(('traefik.http.', 'traefik.tcp.', 'traefik.udp.')) for key in labels),
        'gateway_running_on_backend': bool(gateway['State']['Running'])
            and expected_network in (gateway['NetworkSettings'].get('Networks') or {}),
    }
    return {
        'observed_at': datetime.datetime.now(datetime.timezone.utc).isoformat(),
        'source': 'read-only docker container inspect + docker network inspect',
        'container_id': container['Id'][:12],
        'image': container['Config']['Image'],
        'host_port_bindings': {key: value for key, value in bindings.items() if value},
        'publish_all_ports': host.get('PublishAllPorts', False),
        'networks': networks,
        'network_driver': network.get('Driver'),
        'network_scope': network.get('Scope'),
        'checks': checks,
        'passed': all(checks.values()),
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--container', default='vg-ms-notifications')
    parser.add_argument('--gateway', default='vg-ms-gateway')
    parser.add_argument('--network', required=True, help='Actual PRS5 backend network name')
    args = parser.parse_args()
    try:
        result = evidence(inspect('container', args.container), inspect('container', args.gateway),
                          inspect('network', args.network), args.network)
        print(json.dumps(result, indent=2))
        return 0 if result['passed'] else 1
    except (RuntimeError, subprocess.TimeoutExpired, KeyError, ValueError) as error:
        print(f'Isolation verification could not complete: {type(error).__name__}', file=sys.stderr)
        return 2


if __name__ == '__main__':
    sys.exit(main())
