import unittest
from photo_object_screen import screen,source_blockers
def obj(label,box,score=.9):return dict(label=label,box=box,score=score)
class Tests(unittest.TestCase):
    def test_source_background_car_is_not_automatic_rejection(self):
        car=obj("car",[0,0,100,100])
        other=obj("car",[110,0,150,50])
        self.assertEqual(screen([car,other]),[])
        self.assertIn("Multiple vehicles detected in cutout",screen([car,other],True))
    def test_overlapping_people_and_cars(self):
        car=obj("car",[0,0,100,100])
        self.assertIn("Overlapping vehicles in source",screen([car,obj("car",[70,20,140,80])]))
        person=obj("person",[30,20,45,50],.4)
        self.assertIn("Person overlapping primary vehicle in source",screen([car,person]))
        self.assertIn("Person detected in cutout",screen([car,person],True))
    def test_background_overlap_warns_but_people_hold(self):
        car=obj("car",[0,0,100,100])
        other=obj("car",[70,20,140,80])
        flags=screen([car,other])
        self.assertIn("Overlapping vehicles in source",flags)
        self.assertEqual(source_blockers(flags),[])
        self.assertIn("Multiple vehicles detected in cutout",screen([car,other],True))
        person=obj("person",[30,20,45,50],.4)
        self.assertIn("Person overlapping primary vehicle in source",source_blockers(screen([car,other,person])))
        self.assertIn("No vehicle detected",source_blockers(screen([])))
    def test_missing_vehicle_and_low_confidence(self):
        self.assertIn("No vehicle detected",screen([]))
        self.assertEqual(screen([obj("car",[0,0,100,100]),obj("person",[20,20,30,30],.1)],True),[])
if __name__=="__main__":unittest.main()
