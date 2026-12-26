"""Security regressions for actual Docker topology evidence (no Docker daemon needed)."""
import copy
import importlib.util
from pathlib import Path
import unittest

spec = importlib.util.spec_from_file_location('isolation', Path(__file__).resolve().parents[1] / 'verify-runtime-isolation.py')
isolation = importlib.util.module_from_spec(spec)
spec.loader.exec_module(isolation)


class RuntimeIsolationTest(unittest.TestCase):
    def setUp(self):
        self.container = {
            'Id': 'a' * 64, 'Config': {'Image': 'example.invalid/notifications:test',
                'Labels': {'traefik.enable': 'false'}, 'Env': ['PRIVATE=not-for-output']},
            'State': {'Running': True},
            'HostConfig': {'PortBindings': {}, 'NetworkMode': 'backend', 'PublishAllPorts': False},
            'NetworkSettings': {'Networks': {'backend': {}}, 'Ports': {'5088/tcp': None}},
        }
        self.gateway = {'State': {'Running': True}, 'NetworkSettings': {'Networks': {'backend': {}}}}
        self.network = {'Name': 'backend', 'Driver': 'bridge', 'Scope': 'local', 'Ingress': False}

    def result(self, container=None):
        return isolation.evidence(container or self.container, self.gateway, self.network, 'backend')

    def test_backend_isolation_preserves_gateway_connectivity_and_omits_environment(self):
        result = self.result()
        self.assertTrue(result['passed'])
        self.assertNotIn('not-for-output', str(result))
        self.assertNotIn('Env', str(result))

    def test_public_routes_ports_and_extra_networks_fail(self):
        for mutation in (
            lambda c: c['HostConfig'].update(PortBindings={'5088/tcp': [{'HostPort': '5088'}]}),
            lambda c: c['NetworkSettings']['Ports'].update({'5088/tcp': [{'HostPort': '5088'}]}),
            lambda c: c['HostConfig'].update(NetworkMode='host'),
            lambda c: c['HostConfig'].update(PublishAllPorts=True),
            lambda c: c['NetworkSettings']['Networks'].update({'dokploy-network': {}}),
            lambda c: c['Config']['Labels'].update({'traefik.enable': 'true'}),
            lambda c: c['Config']['Labels'].update({'traefik.http.routers.direct.rule': 'example.invalid'}),
        ):
            container = copy.deepcopy(self.container)
            mutation(container)
            self.assertFalse(self.result(container)['passed'])

    def test_missing_gateway_or_overlay_network_cannot_count_as_verified(self):
        self.gateway['NetworkSettings']['Networks'] = {}
        self.assertFalse(self.result()['passed'])
        self.gateway['NetworkSettings']['Networks'] = {'backend': {}}
        self.network['Driver'] = 'overlay'
        self.assertFalse(self.result()['passed'])


if __name__ == '__main__':
    unittest.main()
