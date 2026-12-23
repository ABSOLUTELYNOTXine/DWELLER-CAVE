# Legacy Forge multipart prototype audit

**Status: archived. This file is not the target architecture or a release-acceptance document.**

This file records the earlier experiment with Forge `PartEntity` children in DWELLER-CAVE. The branch still contains the isolated `MultipartProbe` and a production eighteen-child implementation, with server-side tests from the earlier prototype.

That prototype is not the accepted anatomy geometry design. Its child entities, registration, OBB selection, and parent-routing tests must not be treated as completion of the final model-derived geometry requirement. The current code and its tests are historical implementation evidence only.

The `MultipartProbe` may remain as a narrow Forge API regression fixture while the port is being maintained. It does not define how Raymond's final anatomy is represented. The production child-entity path is not to be extended as the final body geometry.

The final model geometry remains open and must stay separate from world collision, entity pushing, navigation, and articulated-body physics. This archived note intentionally does not specify a hit or damage implementation.

