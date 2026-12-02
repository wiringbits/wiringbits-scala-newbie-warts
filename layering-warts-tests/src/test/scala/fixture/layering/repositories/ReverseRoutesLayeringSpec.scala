package fixture.layering.repositories

import fixture.layering.controllers.routes
import net.wiringbits.warts.Layering
import org.scalatest.funsuite.AnyFunSuite
import org.wartremover.test.WartTestTraverser

class ReverseRoutesLayeringSpec extends AnyFunSuite {
  test("classes listed in a layer leave the layer of their package") {
    // routes and ReverseHomeController live in the controllers package but belong to the routes layer
    val result = WartTestTraverser(Layering) {
      object Probe {
        def url: String = routes.HomeController.index()
      }
    }
    assert(result.errors.isEmpty)
  }
}
